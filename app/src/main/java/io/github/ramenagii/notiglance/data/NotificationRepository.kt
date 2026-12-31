package io.github.ramenagii.notiglance.data

import androidx.room.withTransaction
import io.github.ramenagii.notiglance.data.db.AckStateEntity
import io.github.ramenagii.notiglance.data.db.AppRuleEntity
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.db.NotificationRecordEntity
import io.github.ramenagii.notiglance.data.db.SequenceCounterEntity
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.domain.engine.AdaptiveDensityEngine
import io.github.ramenagii.notiglance.domain.engine.NotificationClassifier
import io.github.ramenagii.notiglance.domain.engine.NotificationNormalizer
import io.github.ramenagii.notiglance.domain.engine.OtpDetector
import io.github.ramenagii.notiglance.domain.model.AppRule
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.DensityMode
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import io.github.ramenagii.notiglance.domain.model.UserSettings
import io.github.ramenagii.notiglance.domain.model.WidgetOverviewSnapshot
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

class NotificationRepository(
    database: Lazy<NotiGlanceDatabase>,
    private val settingsStore: SettingsStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        db: NotiGlanceDatabase,
        settingsStore: SettingsStore,
        clockMs: () -> Long = { System.currentTimeMillis() }
    ) : this(lazyOf(db), settingsStore, clockMs)

    private val db by database
    private val notificationDao by lazy { db.notificationDao() }
    private val ackStateDao by lazy { db.ackStateDao() }
    private val appRuleDao by lazy { db.appRuleDao() }
    private val sequenceDao by lazy { db.sequenceDao() }

    private val _listenerStatus = MutableStateFlow(ListenerStatus.DISCONNECTED)
    val listenerStatus: StateFlow<ListenerStatus> = _listenerStatus.asStateFlow()

    @Volatile
    private var lastDensityMode: DensityMode? = null

    fun setListenerStatus(status: ListenerStatus) {
        _listenerStatus.value = status
    }

    val settingsFlow: Flow<UserSettings> = settingsStore.settingsFlow

    // Defer even the first DAO lookup until collection, off the main thread.
    private fun <T> observeStorage(query: () -> Flow<T>): Flow<T> =
        flow { emitAll(query()) }.flowOn(Dispatchers.IO)

    fun observeAppRules(): Flow<List<AppRule>> = observeStorage {
        appRuleDao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    fun observeAckStates(): Flow<Pair<AckStateEntity, Map<CategoryId, Long>>> = observeStorage {
        ackStateDao.observeAll().map { rows ->
            val global = rows.firstOrNull { it.scopeKey == AckStateEntity.GLOBAL_SCOPE }
                ?: AckStateEntity(AckStateEntity.GLOBAL_SCOPE, 0L, 0L)
            val perCategory = rows
                .filter { it.scopeKey.startsWith("CAT_") }
                .associate { row ->
                    CategoryId.fromNameOrDefault(row.scopeKey.removePrefix("CAT_")) to row.ackSequence
                }
            global to perCategory
        }
    }

    fun observeOverviewSnapshot(
        sizeClass: WidgetSizeClass = WidgetSizeClass.EXPANDED
    ): Flow<WidgetOverviewSnapshot> = observeStorage {
        val now = clockMs()
        val horizonCutoff = now - TimeUnit.HOURS.toMillis(24)
        combine(
            notificationDao.observeOverviewRecords(horizonCutoff),
            observeAckStates(),
            listenerStatus
        ) { records, (globalAck, catAcks), status ->
            val snapshot = AdaptiveDensityEngine.computeSnapshot(
                rawItems = records.map { it.toDomain() },
                globalAckSequence = globalAck.ackSequence,
                globalAckWallTimeMs = globalAck.ackWallTimeMs,
                categoryAckSequences = catAcks,
                sizeClass = sizeClass,
                previousDensityMode = lastDensityMode,
                listenerStatus = status,
                nowMs = clockMs()
            )
            lastDensityMode = snapshot.densityMode
            snapshot
        }
    }

    fun observeCategoryItems(category: CategoryId): Flow<List<NotificationItem>> = observeStorage {
        notificationDao.observeByCategory(category.name).map { list ->
            NotificationNormalizer.filterRedundantGroupSummaries(list.map { it.toDomain() })
        }
    }

    fun observePinnedItems(): Flow<List<NotificationItem>> = observeStorage {
        notificationDao.observePinned().map { rows -> rows.map { it.toDomain() } }
    }

    fun searchItems(query: String, appOnly: Boolean = false): Flow<List<NotificationItem>> = observeStorage {
        notificationDao.search(query.trim(), appOnly = appOnly).map { list ->
            NotificationNormalizer.filterRedundantGroupSummaries(list.map { it.toDomain() })
        }
    }

    suspend fun ingest(input: RawNotificationInput): IngestOutcome {
        val settings = settingsStore.getCurrent()
        return ingestWithSettings(input, settings)
    }

    suspend fun ingestBatch(inputs: List<RawNotificationInput>): List<IngestOutcome> {
        val settings = settingsStore.getCurrent()
        return inputs.map { ingestWithSettings(it, settings) }
    }

    private suspend fun ingestWithSettings(
        input: RawNotificationInput,
        settings: UserSettings
    ): IngestOutcome {
        if (NotificationNormalizer.isNoise(input, settings.filterOngoingNoise)) {
            return IngestOutcome.IgnoredNoise
        }
        if (NotificationNormalizer.isBlankContent(input) && !input.isRedactedSensitive) {
            return IngestOutcome.IgnoredEmpty
        }

        if (settings.hideSensitiveOtp &&
            OtpDetector.isSensitiveOtp(input.title, input.text, input.isRedactedSensitive)
        ) {
            return IngestOutcome.IgnoredSensitiveOtp
        }

        val normalizedTitle = NotificationNormalizer.normalizeTitle(input)
        val normalizedPreview = NotificationNormalizer.normalizePreview(input)
        val contentHash = NotificationNormalizer.computeContentHash(
            title = normalizedTitle,
            preview = normalizedPreview,
            senderName = input.senderName
        )
        val conversationKey = NotificationNormalizer.computeConversationKey(input)

        return db.withTransaction {
            // Serialize with hide/delete and recategorization so a delayed post cannot
            // resurrect hidden content after the user has cleared an app's history.
            val rule = appRuleDao.getRule(input.packageName)?.toDomain()
            if (rule?.isHidden == true) return@withTransaction IngestOutcome.IgnoredHiddenApp
            val classification = NotificationClassifier.classify(input, rule)
            val matched = notificationDao.getByKey(input.notificationKey)
                ?: if (!input.isGroupSummary) notificationDao.getLatestByConversationKey(conversationKey) else null
            // A conversation can move to a new Android key. Keep its history and pin, but
            // follow the latest key for taps and shade removals, including identical reposts.
            val keyChanged = matched != null && matched.notificationKey != input.notificationKey
            val existing = if (matched != null && keyChanged) {
                notificationDao.deleteByKey(matched.notificationKey)
                matched.copy(notificationKey = input.notificationKey, groupKey = input.groupKey)
            } else matched
            if (existing != null && existing.contentHash == contentHash) {
                // Identical re-post: refresh shade active flag without bumping sequence (no false "+1 new")
                if (keyChanged || !existing.isActiveInShade) {
                    notificationDao.upsert(existing.copy(isActiveInShade = true))
                }
                return@withTransaction IngestOutcome.DeduplicatedNoChange(existing.notificationKey)
            }

            val nextSeq = nextSequenceInTx()
            val timestamp = if (input.postTimeMs > 0L) input.postTimeMs else clockMs()
            val entity = if (existing != null) {
                existing.copy(
                    appLabel = input.appLabel,
                    conversationKey = conversationKey,
                    groupKey = input.groupKey ?: existing.groupKey,
                    category = classification.category.name,
                    title = normalizedTitle,
                    textPreview = normalizedPreview,
                    senderName = input.senderName ?: existing.senderName,
                    contentHash = contentHash,
                    lastUpdatedAtMs = timestamp,
                    lastEventSequence = nextSeq,
                    isActiveInShade = true,
                    isGroupSummary = input.isGroupSummary,
                    isDismissedFromOverview = false,
                    updateCount = existing.updateCount + 1,
                    messageCount = maxOf(existing.messageCount + 1, input.messageCountInStyle)
                )
            } else {
                NotificationRecordEntity(
                    notificationKey = input.notificationKey,
                    packageName = input.packageName,
                    appLabel = input.appLabel,
                    conversationKey = conversationKey,
                    groupKey = input.groupKey,
                    category = classification.category.name,
                    title = normalizedTitle,
                    textPreview = normalizedPreview,
                    senderName = input.senderName,
                    contentHash = contentHash,
                    firstSeenAtMs = timestamp,
                    lastUpdatedAtMs = timestamp,
                    lastEventSequence = nextSeq,
                    isActiveInShade = true,
                    isGroupSummary = input.isGroupSummary,
                    isPinned = false,
                    isDismissedFromOverview = false,
                    updateCount = 1,
                    messageCount = input.messageCountInStyle.coerceAtLeast(1)
                )
            }
            notificationDao.upsert(entity)
            IngestOutcome.Stored(
                notificationKey = input.notificationKey,
                sequence = nextSeq,
                isUpdate = existing != null
            )
        }
    }

    /**
     * Marks a notification as no longer active in Android's shade WITHOUT deleting it
     * and WITHOUT altering its acknowledgment status.
     */
    suspend fun onNotificationRemovedFromShade(notificationKey: String) {
        notificationDao.markInactiveInShade(notificationKey)
    }

    suspend fun reconcileActiveShadeKeys(currentlyActiveKeys: Set<String>) {
        val storedActive = notificationDao.getActiveShadeKeys()
        for (key in storedActive) {
            if (key !in currentlyActiveKeys) {
                notificationDao.markInactiveInShade(key)
            }
        }
    }

    /**
     * Atomic global "Caught up": captures the current max sequence inside a Room transaction
     * so any concurrent arrival receives maxSeq + 1 and is guaranteed to show as "+1 new".
     */
    suspend fun acknowledgeAll(): AckStateEntity {
        val now = clockMs()
        return db.withTransaction {
            val currentSeq = maxOf(
                sequenceDao.getCurrent() ?: 0L,
                notificationDao.getMaxEventSequence()
            )
            val existingGlobal = ackStateDao.getByScope(AckStateEntity.GLOBAL_SCOPE)
            val newAckSeq = maxOf(currentSeq, existingGlobal?.ackSequence ?: 0L)
            val updated = AckStateEntity(
                scopeKey = AckStateEntity.GLOBAL_SCOPE,
                ackSequence = newAckSeq,
                ackWallTimeMs = now
            )
            ackStateDao.upsert(updated)
            updated
        }
    }

    suspend fun acknowledgeCategory(category: CategoryId): AckStateEntity {
        val now = clockMs()
        return db.withTransaction {
            val currentSeq = maxOf(
                sequenceDao.getCurrent() ?: 0L,
                notificationDao.getMaxEventSequence()
            )
            val scope = AckStateEntity.categoryScope(category)
            val existing = ackStateDao.getByScope(scope)
            val updated = AckStateEntity(
                scopeKey = scope,
                ackSequence = maxOf(currentSeq, existing?.ackSequence ?: 0L),
                ackWallTimeMs = now
            )
            ackStateDao.upsert(updated)
            updated
        }
    }

    suspend fun buildWidgetSnapshot(
        sizeClass: WidgetSizeClass,
        listenerStatusOverride: ListenerStatus? = null
    ): WidgetOverviewSnapshot = buildWidgetSnapshots(
        settingsStore.getCurrent(), listenerStatusOverride ?: listenerStatus.value, listOf(sizeClass)
    ).getValue(sizeClass)

    // Read records and acknowledgments once so all launcher sizes agree during a burst.
    suspend fun buildWidgetSnapshots(
        settings: UserSettings,
        status: ListenerStatus,
        sizes: List<WidgetSizeClass> = WidgetSizeClass.entries
    ): Map<WidgetSizeClass, WidgetOverviewSnapshot> {
        val now = clockMs()
        val horizonCutoff = now - TimeUnit.HOURS.toMillis(settings.overviewHorizonHours.toLong())
        val (entities, acks) = db.withTransaction {
            notificationDao.getOverviewRecords(horizonCutoff) to ackStateDao.getAll()
        }
        val records = entities.map { it.toDomain() }
        val globalAck = acks.firstOrNull { it.scopeKey == AckStateEntity.GLOBAL_SCOPE }
            ?: AckStateEntity(AckStateEntity.GLOBAL_SCOPE, 0L, 0L)
        val categoryAcks = acks
            .filter { it.scopeKey.startsWith("CAT_") }
            .associate { CategoryId.fromNameOrDefault(it.scopeKey.removePrefix("CAT_")) to it.ackSequence }

        val previous = lastDensityMode
        val snapshots = sizes.associateWith { sizeClass ->
            AdaptiveDensityEngine.computeSnapshot(
                rawItems = records,
                globalAckSequence = globalAck.ackSequence,
                globalAckWallTimeMs = globalAck.ackWallTimeMs,
                categoryAckSequences = categoryAcks,
                sizeClass = sizeClass,
                previousDensityMode = previous,
                listenerStatus = status,
                nowMs = now,
                hidePreviews = settings.hideWidgetPreviews
            )
        }
        snapshots.values.firstOrNull()?.let { lastDensityMode = it.densityMode }
        return snapshots
    }

    suspend fun togglePin(notificationKey: String, pinned: Boolean) {
        notificationDao.setPinned(notificationKey, pinned)
    }

    suspend fun deleteItem(notificationKey: String) {
        notificationDao.deleteByKey(notificationKey)
    }

    suspend fun setAppCategoryOverride(packageName: String, category: CategoryId) {
        db.withTransaction {
            val existing = appRuleDao.getRule(packageName)
            appRuleDao.upsert(
                AppRuleEntity(
                    packageName = packageName,
                    overrideCategory = category.name,
                    isHidden = existing?.isHidden ?: false
                )
            )
            notificationDao.recategorizePackage(packageName, category.name)
        }
    }

    suspend fun setAppHidden(packageName: String, hidden: Boolean) {
        db.withTransaction {
            val existing = appRuleDao.getRule(packageName)
            appRuleDao.upsert(
                AppRuleEntity(
                    packageName = packageName,
                    overrideCategory = existing?.overrideCategory,
                    isHidden = hidden
                )
            )
            if (hidden) {
                notificationDao.deleteByPackage(packageName)
            }
        }
    }

    suspend fun clearAppRule(packageName: String) {
        appRuleDao.delete(packageName)
    }

    suspend fun clearAllHistory() {
        db.withTransaction {
            notificationDao.deleteAll()
            ackStateDao.deleteAll()
        }
    }

    suspend fun pruneExpired(maxRows: Int = MAX_STORED_ROWS): Int {
        val settings = settingsStore.getCurrent()
        val cutoffMs = clockMs() - TimeUnit.DAYS.toMillis(settings.retentionDays.toLong())
        var deleted = notificationDao.deleteExpiredUnpinned(cutoffMs)
        val remaining = notificationDao.countAll()
        if (remaining > maxRows) {
            deleted += notificationDao.trimOldestUnpinned(remaining - maxRows)
        }
        return deleted
    }

    private suspend fun nextSequenceInTx(): Long {
        val current = maxOf(
            sequenceDao.getCurrent() ?: 0L,
            notificationDao.getMaxEventSequence()
        )
        val next = current + 1L
        sequenceDao.upsert(SequenceCounterEntity(id = 1, currentValue = next))
        return next
    }

    companion object {
        const val MAX_STORED_ROWS = 10_000
    }
}
