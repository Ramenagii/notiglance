package io.github.ramenagii.notiglance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notification_records WHERE notification_key = :key LIMIT 1")
    suspend fun getByKey(key: String): NotificationRecordEntity?

    @Query(
        """
        SELECT * FROM notification_records
        WHERE conversation_key = :conversationKey
          AND is_group_summary = 0
        ORDER BY last_updated_at_ms DESC
        LIMIT 1
        """
    )
    suspend fun getLatestByConversationKey(conversationKey: String): NotificationRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NotificationRecordEntity)

    @Query(
        """
        SELECT * FROM notification_records
        WHERE is_pinned = 1 OR is_active_in_shade = 1 OR last_updated_at_ms >= :horizonCutoffMs
        ORDER BY last_updated_at_ms DESC
        """
    )
    suspend fun getOverviewRecords(horizonCutoffMs: Long): List<NotificationRecordEntity>

    @Query(
        """
        SELECT * FROM notification_records
        WHERE is_pinned = 1 OR is_active_in_shade = 1 OR last_updated_at_ms >= :horizonCutoffMs
        ORDER BY last_updated_at_ms DESC
        """
    )
    fun observeOverviewRecords(horizonCutoffMs: Long): Flow<List<NotificationRecordEntity>>

    @Query(
        """
        SELECT * FROM notification_records
        WHERE category = :category
        ORDER BY is_pinned DESC, last_updated_at_ms DESC
        LIMIT :limit
        """
    )
    fun observeByCategory(category: String, limit: Int = 250): Flow<List<NotificationRecordEntity>>

    @Query(
        """
        SELECT * FROM notification_records
        WHERE package_name = :packageName
        ORDER BY is_pinned DESC, last_updated_at_ms DESC
        LIMIT :limit
        """
    )
    fun observeByPackage(packageName: String, limit: Int = 250): Flow<List<NotificationRecordEntity>>

    @Query(
        """
        SELECT * FROM notification_records
        WHERE instr(lower(app_label), lower(:query)) > 0
           OR (:appOnly = 0 AND (
               instr(lower(title), lower(:query)) > 0
               OR instr(lower(text_preview), lower(:query)) > 0
               OR instr(lower(sender_name), lower(:query)) > 0
           ))
        ORDER BY last_updated_at_ms DESC
        LIMIT :limit
        """
    )
    fun search(query: String, limit: Int = 100, appOnly: Boolean = false): Flow<List<NotificationRecordEntity>>

    @Query("SELECT * FROM notification_records WHERE is_pinned = 1 ORDER BY last_updated_at_ms DESC")
    fun observePinned(): Flow<List<NotificationRecordEntity>>

    @Query(
        """
        SELECT * FROM notification_records
        WHERE is_dismissed_from_overview = 1
        ORDER BY last_updated_at_ms DESC
        LIMIT :limit
        """
    )
    fun observeArchived(limit: Int = 250): Flow<List<NotificationRecordEntity>>

    @Query(
        """
        UPDATE notification_records SET seen_sequence = :sequence
        WHERE notification_key = :key AND last_event_sequence = :sequence AND seen_sequence < :sequence
        """
    )
    suspend fun markSeen(key: String, sequence: Long): Int

    // The sequence guard keeps a message that arrives mid-swipe: the row no longer matches.
    @Query(
        """
        UPDATE notification_records SET is_dismissed_from_overview = 1, is_pinned = 0
        WHERE notification_key = :key AND last_event_sequence = :sequence
        """
    )
    suspend fun archive(key: String, sequence: Long): Int

    @Query(
        """
        UPDATE notification_records SET is_dismissed_from_overview = 0, is_pinned = MAX(is_pinned, :pinned)
        WHERE notification_key = :key
        """
    )
    suspend fun unarchive(key: String, pinned: Boolean): Int

    @Query(
        """
        SELECT * FROM notification_records
        WHERE package_name = :packageName AND group_key = :groupKey
        """
    )
    suspend fun getGroup(packageName: String, groupKey: String): List<NotificationRecordEntity>

    @Query("UPDATE notification_records SET is_active_in_shade = 0 WHERE notification_key = :key")
    suspend fun markInactiveInShade(key: String)

    @Query("SELECT notification_key FROM notification_records WHERE is_active_in_shade = 1")
    suspend fun getActiveShadeKeys(): List<String>

    @Query("UPDATE notification_records SET is_pinned = :pinned, is_dismissed_from_overview = CASE WHEN :pinned THEN 0 ELSE is_dismissed_from_overview END WHERE notification_key = :key")
    suspend fun setPinned(key: String, pinned: Boolean)

    @Query("UPDATE notification_records SET category = :category WHERE package_name = :packageName")
    suspend fun recategorizePackage(packageName: String, category: String)

    @Query("DELETE FROM notification_records WHERE package_name = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM notification_records WHERE notification_key = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM notification_records")
    suspend fun deleteAll()

    @Query("SELECT COALESCE(MAX(last_event_sequence), 0) FROM notification_records")
    suspend fun getMaxEventSequence(): Long

    @Query("DELETE FROM notification_records WHERE is_pinned = 0 AND is_active_in_shade = 0 AND last_updated_at_ms < :cutoffMs")
    suspend fun deleteExpiredUnpinned(cutoffMs: Long): Int

    @Query("SELECT COUNT(*) FROM notification_records")
    suspend fun countAll(): Int

    @Query(
        """
        DELETE FROM notification_records
        WHERE notification_key IN (
            SELECT notification_key FROM notification_records
            WHERE is_pinned = 0 AND is_active_in_shade = 0
            ORDER BY last_updated_at_ms ASC
            LIMIT :excessCount
        )
        """
    )
    suspend fun trimOldestUnpinned(excessCount: Int): Int
}

@Dao
interface DeletedAlertDao {
    @Query("SELECT * FROM deleted_alerts WHERE notification_key = :key LIMIT 1")
    suspend fun get(key: String): DeletedAlertEntity?

    @Query(
        """
        SELECT * FROM deleted_alerts WHERE conversation_key = :conversationKey
        ORDER BY last_updated_at_ms DESC LIMIT 1
        """
    )
    suspend fun getLatestByConversationKey(conversationKey: String): DeletedAlertEntity?

    @Query("UPDATE deleted_alerts SET is_active_in_shade = 0 WHERE notification_key = :key")
    suspend fun markInactive(key: String)

    // Reconnection also removes stale markers, but the listener can stay bound for weeks.
    @Query("DELETE FROM deleted_alerts WHERE is_active_in_shade = 0 AND last_updated_at_ms < :cutoffMs")
    suspend fun deleteExpiredInactive(cutoffMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DeletedAlertEntity)

    @Query(
        """
        INSERT OR REPLACE INTO deleted_alerts
            (notification_key, content_hash, conversation_key, last_updated_at_ms, is_active_in_shade)
        SELECT notification_key, content_hash, conversation_key, last_updated_at_ms, 1
        FROM notification_records WHERE is_active_in_shade = 1
        """
    )
    suspend fun rememberAllActive()

    @Query("SELECT notification_key FROM deleted_alerts")
    suspend fun getKeys(): List<String>

    @Query("DELETE FROM deleted_alerts WHERE notification_key = :key")
    suspend fun delete(key: String): Int
}

@Dao
interface AckStateDao {
    @Query("SELECT * FROM ack_state")
    suspend fun getAll(): List<AckStateEntity>

    @Query("SELECT * FROM ack_state")
    fun observeAll(): Flow<List<AckStateEntity>>

    @Query("SELECT * FROM ack_state WHERE scope_key = :scopeKey LIMIT 1")
    suspend fun getByScope(scopeKey: String): AckStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AckStateEntity)

    @Query("DELETE FROM ack_state")
    suspend fun deleteAll()
}

@Dao
interface AppRuleDao {
    @Query("SELECT * FROM app_rules WHERE package_name = :packageName LIMIT 1")
    suspend fun getRule(packageName: String): AppRuleEntity?

    @Query("SELECT * FROM app_rules ORDER BY package_name ASC")
    fun observeAll(): Flow<List<AppRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppRuleEntity)

    @Query("DELETE FROM app_rules WHERE package_name = :packageName")
    suspend fun delete(packageName: String)
}

@Dao
interface SequenceDao {
    @Query("SELECT current_value FROM sequence_counter WHERE id = 1")
    suspend fun getCurrent(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SequenceCounterEntity)
}
