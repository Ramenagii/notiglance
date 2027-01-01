package io.github.ramenagii.notiglance.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NotificationRecordEntity::class,
        AckStateEntity::class,
        AppRuleEntity::class,
        SequenceCounterEntity::class,
        DeletedAlertEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class NotiGlanceDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao
    abstract fun deletedAlertDao(): DeletedAlertDao
    abstract fun ackStateDao(): AckStateDao
    abstract fun appRuleDao(): AppRuleDao
    abstract fun sequenceDao(): SequenceDao

    companion object {
        private const val DB_NAME = "notiglance_notifications.db"

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_alerts` (`notification_key` TEXT NOT NULL, " +
                        "`content_hash` TEXT NOT NULL, `conversation_key` TEXT NOT NULL, " +
                        "`last_updated_at_ms` INTEGER NOT NULL, `is_active_in_shade` INTEGER NOT NULL, PRIMARY KEY(`notification_key`))"
                )
            }
        }

        fun exists(context: Context): Boolean = context.getDatabasePath(DB_NAME).exists()

        fun create(context: Context): NotiGlanceDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                NotiGlanceDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
        }
    }
}
