package io.github.ramenagii.notiglance.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.debug.SyntheticNotificationGenerator
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NotificationRepositoryTest {

    private lateinit var db: NotiGlanceDatabase
    private lateinit var repository: NotificationRepository
    private var fakeNowMs = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NotiGlanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NotificationRepository(
            db = db,
            settingsStore = SettingsStore(context),
            clockMs = { fakeNowMs }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun endToEndVerticalSlice_capture_clearAll_caughtUp_andNextArrival() = runBlocking {
        // 1. Capture 3 notifications across People, Money, Deliveries
        val low = SyntheticNotificationGenerator.lowVolumeScenario(fakeNowMs)
        repository.ingestBatch(low)

        val initial = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, initial.totalCount)
        assertEquals(3, initial.totalNewCount)

        // 2. Simulate Clear All in Android shade -> items MUST be retained without loss
        low.forEach { repository.onNotificationRemovedFromShade(it.notificationKey) }
        val afterClearAll = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, afterClearAll.totalCount)
        assertEquals(3, afterClearAll.totalNewCount)

        // 3. Tap "Caught up" -> new count resets to 0, retained count stays 3
        repository.acknowledgeAll()
        val afterAck = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, afterAck.totalCount)
        assertEquals(0, afterAck.totalNewCount)

        // 4. Identical re-post does NOT create false "+1 new"
        val repostOutcome = repository.ingest(low.first())
        assertTrue(repostOutcome is IngestOutcome.DeduplicatedNoChange)
        assertEquals(0, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)

        // 5. New arrival after Caught up immediately shows "+1 new"
        val newAlert = RawNotificationInput(
            notificationKey = "syn:new:after:ack",
            packageName = "com.Slack",
            appLabel = "Slack",
            postTimeMs = fakeNowMs + 5_000L,
            title = "#incidents",
            text = "Deploy succeeded"
        )
        repository.ingest(newAlert)
        val afterNewArrival = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(4, afterNewArrival.totalCount)
        assertEquals(1, afterNewArrival.totalNewCount)
        assertEquals(1, afterNewArrival.categories.first { it.category == CategoryId.WORK }.newCount)
    }

    @Test
    fun conversationFollowsReplacementKeysAcrossIdenticalAndChangedPosts() = runBlocking {
        val dao = db.notificationDao()
        val original = RawNotificationInput(
            notificationKey = "first",
            packageName = "com.example.chat",
            appLabel = "Chat",
            postTimeMs = fakeNowMs,
            title = "Same conversation",
            androidCategory = "msg",
            text = "First message"
        )
        val first = repository.ingest(original) as IngestOutcome.Stored
        repository.togglePin(original.notificationKey, true)
        repository.acknowledgeAll()

        val repost = original.copy(notificationKey = "second", postTimeMs = fakeNowMs + 1)
        assertEquals(IngestOutcome.DeduplicatedNoChange("second"), repository.ingest(repost))
        assertEquals(null, dao.getByKey("first"))
        assertEquals(first.sequence, checkNotNull(dao.getByKey("second")).lastEventSequence)
        assertEquals(0, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)

        val update = original.copy(notificationKey = "third", text = "Next message", postTimeMs = fakeNowMs + 2)
        val result = repository.ingest(update) as IngestOutcome.Stored
        assertTrue(result.isUpdate)
        assertEquals(1, dao.countAll())
        repository.onNotificationRemovedFromShade("second")
        val current = checkNotNull(dao.getByKey("third"))
        assertTrue(current.isPinned && current.isActiveInShade)
        assertEquals(listOf("third"), repository.observePinnedItems().first().map { it.notificationKey })
        assertEquals(2, current.updateCount)
        assertEquals(result.sequence, current.lastEventSequence)
        repository.onNotificationRemovedFromShade("third")
        assertEquals(false, dao.getByKey("third")?.isActiveInShade)
        assertEquals(1, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)
    }

    @Test
    fun filtersOtpAndOngoingNoiseAndCountsGroupChildrenAccurately() = runBlocking {
        val otpAndNoise = SyntheticNotificationGenerator.otpAndNoiseScenario(fakeNowMs)
        val outcomes = repository.ingestBatch(otpAndNoise)
        assertTrue(outcomes[0] is IngestOutcome.IgnoredSensitiveOtp)
        assertTrue(outcomes[1] is IngestOutcome.IgnoredNoise)
        assertTrue(outcomes[2] is IngestOutcome.IgnoredNoise)

        val groupEvents = SyntheticNotificationGenerator.groupSummaryAndChildrenScenario(fakeNowMs)
        repository.ingestBatch(groupEvents)

        val snapshot = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(1, snapshot.totalCount) // 4 messages from same conversation compiled into 1 row, summary excluded
        assertEquals(1, snapshot.totalNewCount)
    }
    @Test fun widgetSizesShareOneAcknowledgmentBoundary() = runBlocking {
        repository.ingestBatch(SyntheticNotificationGenerator.mediumVolumeScenario(fakeNowMs))
        val settings = io.github.ramenagii.notiglance.domain.model.UserSettings()
        val status = io.github.ramenagii.notiglance.domain.model.ListenerStatus.CONNECTED
        val before = repository.buildWidgetSnapshots(settings, status)
        assertEquals(WidgetSizeClass.entries.toSet(), before.keys)
        val count = before.values.first().totalNewCount
        assertTrue(count > 0 && before.values.all { it.totalNewCount == count })
        repository.acknowledgeAll()
        val after = repository.buildWidgetSnapshots(settings, status)
        assertTrue(after.values.all { it.totalNewCount == 0 && it.totalCount == count })
    }

    @Test fun privacyPreservesCountsAndLimitsSearchToAppNames() = runBlocking {
        val input = RawNotificationInput("first", "shop.sample", "Corner Shop", fakeNowMs,
            title = "Private order", text = "Save 30% today")
        repository.ingest(input)
        repository.ingest(input.copy(notificationKey = "two", title = "Receipt", text = "Thanks"))
        assertEquals(1, repository.searchItems("%").first().size)
        assertEquals(0, repository.searchItems("_").first().size)
        assertEquals(0, repository.searchItems("order", appOnly = true).first().size)
        assertEquals(2, repository.searchItems("SHOP", appOnly = true).first().size)
        val snapshots = repository.buildWidgetSnapshots(
            repository.settingsFlow.first().copy(hideWidgetPreviews = true),
            io.github.ramenagii.notiglance.domain.model.ListenerStatus.CONNECTED
        )
        assertTrue(snapshots.values.all { it.totalCount == 2 && it.totalNewCount == 2 })
        assertTrue(snapshots.values.all { it.categories.all { row -> row.previewLines.isEmpty() } })
        repository.setAppHidden(input.packageName, true)
        assertEquals(IngestOutcome.IgnoredHiddenApp, repository.ingest(input))
        assertTrue(repository.searchItems("").first().isEmpty())
    }

    private fun chat(key: String, text: String, at: Long, group: String? = null) = RawNotificationInput(
        key, "com.whatsapp", "WhatsApp", at, androidCategory = "msg", title = "Ana", senderName = "Ana",
        text = text, groupKey = group
    )

    private suspend fun recent() = repository.searchItems("").first()
    private suspend fun total() = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalCount

    @Test fun archivingHidesAnItemUntilUndoOrANewMessage() = runBlocking {
        repository.ingest(chat("a", "Hi", fakeNowMs))
        repository.togglePin("a", true)
        val item = recent().single()
        assertTrue(repository.archiveItem(item))
        assertEquals(0, total())
        assertTrue(recent().isEmpty() && repository.observeCategoryItems(CategoryId.PEOPLE).first().isEmpty())
        assertTrue(repository.observePinnedItems().first().isEmpty())
        assertEquals("a", repository.observeArchivedItems().first().single().notificationKey)
        assertEquals("a", repository.searchItems("Hi").first().single().notificationKey)

        // The listener reconnecting must not bring it back
        repository.ingest(chat("a", "Hi", fakeNowMs))
        assertEquals(0, total())

        assertTrue(repository.unarchiveItem("a", pinned = true))
        assertTrue(recent().single().isPinned)

        repository.archiveItem(recent().single())
        repository.ingest(chat("a", "Are you there?", fakeNowMs + 1))
        assertEquals("Are you there?", recent().single().textPreview)
    }

    @Test fun aMessageArrivingMidSwipeIsNeitherArchivedNorDeleted() = runBlocking {
        repository.ingest(chat("a", "Hi", fakeNowMs))
        val seen = recent().single()
        repository.ingest(chat("a", "Urgent", fakeNowMs + 1))
        assertEquals(false, repository.archiveItem(seen))
        assertEquals(null, repository.deleteItem(seen))
        assertEquals("Urgent", recent().single().textPreview)
    }

    @Test fun deletedAlertsStayDeletedWhileStillInTheShadeAndCanBeRestored() = runBlocking {
        val old = chat("a", "Hi", fakeNowMs)
        val latest = chat("b", "Hello?", fakeNowMs + 1)
        repository.ingestBatch(listOf(old, latest))
        val deleted = checkNotNull(repository.deleteItem(recent().single()))
        // Reconnecting replays both alerts. The older one then outlives the one that was deleted.
        assertEquals(listOf(IngestOutcome.IgnoredDeleted, IngestOutcome.IgnoredDeleted), repository.ingestBatch(listOf(old, latest)))
        repository.onNotificationRemovedFromShade("b")
        repeat(2) {
            assertEquals(IngestOutcome.IgnoredDeleted, repository.ingest(old))
            repository.reconcileActiveShadeKeys(setOf("a"))
        }
        assertEquals(0, total())
        repository.undoDelete(deleted)
        assertEquals("Hello?", recent().single().textPreview)
        assertEquals(false, recent().single().isActiveInShade)
        repository.deleteItem(recent().single())
        assertTrue(repository.ingest(chat("c", "New", fakeNowMs + 2)) is IngestOutcome.Stored)
    }

    @Test fun clearedHistoryDoesNotReturnFromTheShade() = runBlocking {
        val alerts = SyntheticNotificationGenerator.mediumVolumeScenario(fakeNowMs)
        repository.ingestBatch(alerts)
        repository.clearAllHistory()
        assertTrue(repository.ingestBatch(alerts).all { it == IngestOutcome.IgnoredDeleted })
        assertEquals(0, total())
    }

    @Test fun groupSummaryDoesNotReplaceArchivedOrDeletedMessages() = runBlocking {
        repository.ingestBatch(SyntheticNotificationGenerator.groupSummaryAndChildrenScenario(fakeNowMs))
        val item = recent().single()
        repository.archiveItem(item)
        assertTrue(recent().isEmpty())
        assertEquals(0, total())
        repository.unarchiveItem(item.notificationKey)
        val deleted = checkNotNull(repository.deleteItem(recent().single()))
        assertEquals(0, db.notificationDao().countAll())
        repository.undoDelete(deleted)
        assertEquals(1, recent().size)
        assertEquals(2, db.notificationDao().countAll())
    }

    @Test fun reconnectingKeepsTheNewestMessageAndAcknowledgment() = runBlocking {
        val old = chat("a", "First", fakeNowMs)
        val latest = chat("b", "Second", fakeNowMs + 1)
        repository.ingestBatch(listOf(old, latest))
        repository.acknowledgeAll()
        repository.ingestBatch(listOf(old, latest))
        assertEquals("Second", recent().single().textPreview)
        assertEquals(0, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)
    }

    @Test fun separatePaymentsWithTheSameTitleAreBothKept() = runBlocking {
        listOf("₱100 from Ana", "₱900 from Ben").forEachIndexed { i, text ->
            repository.ingest(RawNotificationInput("pay$i", "com.globe.gcash.android", "GCash", fakeNowMs + i,
                title = "Money Received", text = text))
        }
        assertEquals(2, total())
    }

    @Test fun pruningKeepsAlertsThatAreStillInTheShade() = runBlocking {
        repository.ingest(chat("a", "Hi", fakeNowMs))
        fakeNowMs += 60L * 24 * 60 * 60 * 1000
        assertEquals(0, repository.pruneExpired())
        repository.onNotificationRemovedFromShade("a")
        assertEquals(1, repository.pruneExpired())
    }

    @Test fun previewOnlyMarksTheOpenedRevision() = runBlocking {
        val first = chat("a", "Hello", fakeNowMs)
        repository.ingest(first)
        repository.ingest(chat("b", "Lunch", fakeNowMs + 1).copy(title = "Ben", senderName = "Ben"))
        val item = recent().first { it.notificationKey == "a" }
        assertTrue(repository.markSeen(item))
        assertEquals(false, repository.markSeen(item))
        repository.ingest(first)
        val snapshot = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(2, snapshot.totalCount)
        assertEquals(1, snapshot.totalNewCount)
        assertEquals(1, repository.observeAppGroups().first().single().newCount)
        assertEquals(0L, repository.observeAckStates().first().first.ackSequence)
        repository.ingest(chat("a", "Updated", fakeNowMs + 2))
        assertEquals(false, repository.markSeen(item))
        assertEquals(2, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)
        repository.acknowledgeAll()
        assertEquals(2, recent().size)
        assertEquals(0, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)
    }

    @Test fun upgradingKeepsSavedNotifications() = verifyUpgrade(1)
    @Test fun upgradingPreviewKeepsSavedNotifications() = verifyUpgrade(2)

    private fun verifyUpgrade(version: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration.db"
        context.deleteDatabase(name)
        val schema = org.json.JSONObject(java.io.File(
            "schemas/io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase/$version.json").readText()).getJSONObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                fun create(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", table.getString("tableName")))
                create(table.getString("createSql"))
                table.optJSONArray("indices")?.let { for (n in 0 until it.length()) create(it.getJSONObject(n).getString("createSql")) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO notification_records VALUES ('k','p','App','c',NULL,'PEOPLE','Ana','Kept',NULL,'h',1,1,1,0,0,0,0,1,1)")
            old.version = version
        }
        val upgraded = Room.databaseBuilder(context, NotiGlanceDatabase::class.java, name)
            .addMigrations(NotiGlanceDatabase.MIGRATION_1_2, NotiGlanceDatabase.MIGRATION_2_3).build()
        try {
            assertEquals(0L, upgraded.notificationDao().getByKey("k")?.seenSequence)
            assertEquals("Kept", upgraded.notificationDao().getByKey("k")?.textPreview)
            assertEquals(null, upgraded.deletedAlertDao().get("k"))
        } finally {
            upgraded.close()
        }
    }
}
