package com.kuneplay.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WatchlistEntity::class,
        PlaybackHistoryEntity::class,
        TopTenEntity::class,
        DownloadAuthContextEntity::class,
        WatchActivityEntity::class,
        ProfileWatchActivityEntity::class,
    ],
    version = 10,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun topTenDao(): TopTenDao
    abstract fun downloadAuthContextDao(): DownloadAuthContextDao
    abstract fun watchActivityDao(): WatchActivityDao
    abstract fun profileWatchActivityDao(): ProfileWatchActivityDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playback_history ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playback_history ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playback_history ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE watchlist ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE watchlist ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE watchlist ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_activity` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `activityDate` TEXT NOT NULL,
                        `watchSeconds` INTEGER NOT NULL,
                        `sessionsCount` INTEGER NOT NULL,
                        `lastMediaId` TEXT,
                        `isSynced` INTEGER NOT NULL,
                        `clientUpdatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_watch_activity_userId_activityDate` " +
                        "ON `watch_activity` (`userId`, `activityDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_watch_activity_userId_isSynced` " +
                        "ON `watch_activity` (`userId`, `isSynced`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_watch_activity` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `activityDate` TEXT NOT NULL,
                        `watchSeconds` INTEGER NOT NULL,
                        `isSynced` INTEGER NOT NULL,
                        `clientUpdatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_profile_watch_activity_userId_profileId` " +
                        "ON `profile_watch_activity` (`userId`, `profileId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_profile_watch_activity_userId_profileId_activityDate` " +
                        "ON `profile_watch_activity` (`userId`, `profileId`, `activityDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_profile_watch_activity_userId_isSynced` " +
                        "ON `profile_watch_activity` (`userId`, `isSynced`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kuneplay_database"
                )
                .addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6)
                .build()
                .also { instance = it }
            }
        }
    }
}
