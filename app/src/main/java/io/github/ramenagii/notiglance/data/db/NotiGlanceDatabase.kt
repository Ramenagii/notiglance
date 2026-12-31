package io.github.ramenagii.notiglance.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NotificationRecordEntity::class,
        AckStateEntity::class,
        AppRuleEntity::class,
        SequenceCounterEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class NotiGlanceDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao
    abstract fun ackStateDao(): AckStateDao
    abstract fun appRuleDao(): AppRuleDao
    abstract fun sequenceDao(): SequenceDao

    companion object {
        private const val DB_NAME = "notiglance_notifications.db"

        fun exists(context: Context): Boolean = context.getDatabasePath(DB_NAME).exists()

        fun create(context: Context): NotiGlanceDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                NotiGlanceDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
        }
    }
}
