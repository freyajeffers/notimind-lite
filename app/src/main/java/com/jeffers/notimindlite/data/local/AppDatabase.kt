package com.jeffers.notimindlite.data.local

import android.content.Context
import android.os.UserManager
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jeffers.notimindlite.data.local.migration.EncryptionMigrationConsent
import com.jeffers.notimindlite.data.local.migration.MigrationRunner
import com.jeffers.notimindlite.data.local.migration.MigrationState
import com.jeffers.notimindlite.util.AppLogger
import com.jeffers.notimindlite.util.DatabaseLockManager

@Database(
    entities = [
        NotificationEntity::class,
        AppEntity::class,
        NotificationFtsEntity::class,
        BackupRecord::class,
        NotificationGroupEntity::class
    ],
    version = 21,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao

    abstract fun notificationGroupDao(): NotificationGroupDao

    abstract fun notificationGroupDetailDao(): NotificationGroupDetailDao

    abstract fun notificationQueryDao(): NotificationQueryDao

    abstract fun appDao(): AppDao

    abstract fun backupDao(): BackupDao

    companion object {
        const val DATABASE_VERSION = 21
        const val DE_DATABASE_NAME = "notimind_de.db"
        const val CE_DATABASE_NAME = "notimind_lite_database"

        private const val DB_VERSION_1 = 1
        private const val DB_VERSION_2 = 2
        private const val DB_VERSION_3 = 3
        private const val DB_VERSION_4 = 4
        private const val DB_VERSION_5 = 5
        private const val DB_VERSION_6 = 6
        private const val DB_VERSION_7 = 7
        private const val DB_VERSION_8 = 8
        private const val DB_VERSION_9 = 9
        private const val DB_VERSION_10 = 10
        private const val DB_VERSION_11 = 11
        private const val DB_VERSION_12 = 12
        private const val DB_VERSION_13 = 13
        private const val DB_VERSION_14 = 14
        private const val DB_VERSION_15 = 15
        private const val DB_VERSION_16 = 16
        private const val DB_VERSION_17 = 17
        private const val DB_VERSION_18 = 18
        private const val DB_VERSION_19 = 19
        private const val DB_VERSION_20 = 20
        private const val DB_VERSION_21 = 21

        // SQLite PRAGMA tuning values applied on first DB open (idempotent, advisory only).
        // Centralised as constants so detekt MagicNumber rule is satisfied and the values
        // are documented in one place.
        private const val PRAGMA_SYNCHRONOUS_NORMAL = "PRAGMA synchronous = NORMAL"
        private const val PRAGMA_TEMP_STORE_MEMORY = "PRAGMA temp_store = MEMORY"
        private const val PRAGMA_MMAP_SIZE_BYTES = "PRAGMA mmap_size = 268435456" // 256 MiB
        private const val PRAGMA_CACHE_SIZE_KB = "PRAGMA cache_size = -8000" // 8 MiB
        private const val PRAGMA_BUSY_TIMEOUT_MS = "PRAGMA busy_timeout = 5000"

        private val PRAGMA_TUNING = listOf(
            PRAGMA_SYNCHRONOUS_NORMAL,
            PRAGMA_TEMP_STORE_MEMORY,
            PRAGMA_MMAP_SIZE_BYTES,
            PRAGMA_CACHE_SIZE_KB,
            PRAGMA_BUSY_TIMEOUT_MS,
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        private var deInstance: AppDatabase? = null

        @Volatile
        private var ceInstance: AppDatabase? = null

        @Volatile
        private var ceProfileId: String? = null

        val MIGRATION_1_2 = object : Migration(DB_VERSION_1, DB_VERSION_2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_key` ON `notifications` (`key`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(DB_VERSION_2, DB_VERSION_3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ensure key unique index exists
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_key` ON `notifications` (`key`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(DB_VERSION_3, DB_VERSION_4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `category` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `channelId` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(DB_VERSION_4, DB_VERSION_5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `subText` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `bigText` TEXT")
            }
        }

        val MIGRATION_5_6 = object : Migration(DB_VERSION_5, DB_VERSION_6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `groupKey` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isOngoing` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isClearable` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `actionsCount` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(DB_VERSION_6, DB_VERSION_7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `dismissReason` INTEGER")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `dismissTime` INTEGER")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `intentUri` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `actionLabels` TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(DB_VERSION_7, DB_VERSION_8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_postTime` ON `notifications` (`postTime`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(DB_VERSION_8, DB_VERSION_9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add new columns with safe default values to preserve existing records
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `lastUpdatedTime` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `updateCount` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isRead` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isGroupSummary` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `inboxLinesJson` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `smallIconRes` INTEGER NOT NULL DEFAULT 0")

                // Add performance composite indices
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_postTime`
                    ON `notifications` (`isDismissed`, `postTime`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_dismissTime`
                    ON `notifications` (`isDismissed`, `dismissTime`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_notifications_packageName_isDismissed`
                    ON `notifications` (`packageName`, `isDismissed`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_notifications_isPinned_postTime`
                    ON `notifications` (`isPinned`, `postTime`)
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_isRead` ON `notifications` (`isRead`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(DB_VERSION_9, DB_VERSION_10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create normalized apps table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `apps` (
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `firstSeenTime` INTEGER NOT NULL DEFAULT 0,
                        `lastSeenTime` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`packageName`)
                    )
                    """.trimIndent()
                )

                // 2. Populate apps table from existing notification records to preserve historical app names
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `apps` (`packageName`, `appName`, `firstSeenTime`, `lastSeenTime`)
                    SELECT `packageName`, `appName`, MIN(`postTime`), MAX(`postTime`)
                    FROM `notifications`
                    WHERE `packageName` != ''
                    GROUP BY `packageName`
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(DB_VERSION_10, DB_VERSION_11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_notifications_packageName`
                    ON `notifications` (`packageName`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(DB_VERSION_11, DB_VERSION_12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `appIconUri` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `appIconUri` TEXT")
            }
        }

        val MIGRATION_12_13 = object : Migration(DB_VERSION_12, DB_VERSION_13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `statusBarIconRes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `statusBarIconPackage` TEXT")
            }
        }

        val MIGRATION_13_14 = object : Migration(DB_VERSION_13, DB_VERSION_14) {
            // NOTE [F-A, 2026-09-02 audit]: This migration manually creates the
            // `notifications_fts` contentless FTS4 table with `content=`notifications`'.
            // NotificationFtsEntity is also annotated `@Fts4(contentEntity = NotificationEntity::class)`
            // which causes Room's KSP processor to generate sync triggers. The two sets of
            // triggers coexist; SQLite allows it because the manual table is `IF NOT EXISTS`
            // and Room's generated triggers have the standard `room_fts_content_sync_*` names.
            // Do NOT change this migration's DDL without reviewing the FTS trigger interaction.
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `notifications_fts` USING fts4(
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        content=`notifications`
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `notifications_fts` (`docid`, `title`, `content`, `appName`, `packageName`)
                    SELECT `id`, `title`, `content`, `appName`, `packageName` FROM `notifications`
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(DB_VERSION_14, DB_VERSION_15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `lastSyncedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `lastSyncedAt` INTEGER NOT NULL DEFAULT 0")

                // Deduplicate any duplicate keys prior to creating unique index
                db.execSQL(
                    """
                    DELETE FROM `notifications`
                    WHERE `id` NOT IN (
                        SELECT MIN(`id`)
                        FROM `notifications`
                        GROUP BY `key`
                    )
                    """.trimIndent()
                )

                // Ensure required unique index on key exists
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_key` ON `notifications` (`key`)")

                // Drop obsolete single-column indices that were replaced or are not declared in NotificationEntity
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_isDismissed` ")
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_isPinned` ")
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_packageName` ")
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_postTime` ")
            }
        }

        val MIGRATION_15_16 = object : Migration(DB_VERSION_15, DB_VERSION_16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!tableExists(db, "backup_records")) {
                    db.execSQL(
                        "CREATE TABLE `backup_records` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`actionType` TEXT NOT NULL DEFAULT 'UNKNOWN', " +
                            "`fileHash` TEXT NOT NULL, " +
                            "`signature` TEXT NOT NULL, " +
                            "`timestamp` INTEGER NOT NULL, " +
                            "`fileName` TEXT, `logMessage` TEXT, " +
                            "`encryptionKeyBase64` TEXT)"
                    )
                } else {
                    addColumnIfMissing(db, "backup_records", "actionType", "TEXT NOT NULL DEFAULT 'UNKNOWN'")
                    addColumnIfMissing(db, "backup_records", "logMessage", "TEXT")
                    addColumnIfMissing(db, "backup_records", "encryptionKeyBase64", "TEXT")
                }
            }
        }

        val MIGRATION_16_17 = object : Migration(DB_VERSION_16, DB_VERSION_17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `embedding` BLOB")
            }
        }

        // split. Migration version numbers are part of the Room schema contract.
        val MIGRATION_17_18 = object : Migration(DB_VERSION_17, DB_VERSION_18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_packageName_isDismissed`")
                db.execSQL("DROP INDEX IF EXISTS `index_notifications_isRead`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_isOngoing_postTime` " +
                        "ON `notifications` (`isDismissed`, `isOngoing`, `postTime`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_dismissReason_dismissTime` " +
                        "ON `notifications` (`isDismissed`, `dismissReason`, `dismissTime`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_packageName_isDismissed_postTime` " +
                        "ON `notifications` (`packageName`, `isDismissed`, `postTime`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_isRead_isDismissed` " +
                        "ON `notifications` (`isRead`, `isDismissed`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_syncStatus` " +
                        "ON `notifications` (`syncStatus`)"
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(DB_VERSION_18, DB_VERSION_19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateNotificationGroups(db)
                createNotificationGroupTriggers(db)
            }
        }

        val MIGRATION_19_20 = object : Migration(DB_VERSION_19, DB_VERSION_20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `restoreMetadataJson` TEXT")
            }
        }

        /**
         * Version 21 declares column defaults on the entity that earlier migrations already
         * applied with `ALTER TABLE ... DEFAULT`, so the stored schema and the exported
         * schema now agree. Existing databases already hold those defaults; only the
         * identity hash changes, which is why the version bump is required.
         */
        val MIGRATION_20_21 = object : Migration(DB_VERSION_20, DB_VERSION_21) {
            // v21 declares foreign keys from notifications to apps and notification_groups.
            // Upgraded databases never had them, and AppDao deletes from apps without
            // cascading, so child rows can outlive their parent. Those rows keep a
            // synthesised parent instead of being dropped, then the table is rebuilt so
            // Room's schema validation accepts it.
            override fun migrate(db: SupportSQLiteDatabase) {
                backfillOrphanApps(db)
                backfillOrphanGroups(db)
                rebuildNotificationsTable(db)
                recreateNotificationIndexes(db)
                createNotificationGroupTriggers(db)
                recreateFtsSyncTriggers(db)
                rebuildFtsIndex(db)
            }
        }

        private const val NOTIFICATIONS_COLUMNS =
            "`id`, `key`, `packageName`, `appName`, `appIconUri`, `title`, `content`, `postTime`, " +
                "`lastUpdatedTime`, `updateCount`, `isDismissed`, `isPersistent`, `isRead`, " +
                "`isGroupSummary`, `category`, `channelId`, `subText`, `bigText`, `inboxLinesJson`, " +
                "`priority`, `groupKey`, `isOngoing`, `isClearable`, `actionsCount`, `dismissReason`, " +
                "`dismissTime`, `intentUri`, `isPinned`, `actionLabels`, `smallIconRes`, " +
                "`restoreMetadataJson`, `syncStatus`, `lastSyncedAt`, `embedding`"

        private const val CREATE_NOTIFICATIONS_V21 = """CREATE TABLE IF NOT EXISTS `notifications_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `key` TEXT NOT NULL, `packageName` TEXT NOT NULL, `appName` TEXT NOT NULL,
            `appIconUri` TEXT, `title` TEXT NOT NULL, `content` TEXT NOT NULL,
            `postTime` INTEGER NOT NULL, `lastUpdatedTime` INTEGER NOT NULL DEFAULT 0,
            `updateCount` INTEGER NOT NULL DEFAULT 1, `isDismissed` INTEGER NOT NULL,
            `isPersistent` INTEGER NOT NULL, `isRead` INTEGER NOT NULL DEFAULT 0,
            `isGroupSummary` INTEGER NOT NULL DEFAULT 0, `category` TEXT, `channelId` TEXT,
            `subText` TEXT, `bigText` TEXT, `inboxLinesJson` TEXT, `priority` INTEGER NOT NULL,
            `groupKey` TEXT, `isOngoing` INTEGER NOT NULL DEFAULT 0,
            `isClearable` INTEGER NOT NULL DEFAULT 1, `actionsCount` INTEGER NOT NULL DEFAULT 0,
            `dismissReason` INTEGER, `dismissTime` INTEGER, `intentUri` TEXT,
            `isPinned` INTEGER NOT NULL DEFAULT 0, `actionLabels` TEXT,
            `smallIconRes` INTEGER NOT NULL DEFAULT 0, `restoreMetadataJson` TEXT,
            `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_UPLOAD',
            `lastSyncedAt` INTEGER NOT NULL DEFAULT 0, `embedding` BLOB,
            FOREIGN KEY(`packageName`) REFERENCES `apps`(`packageName`)
                ON UPDATE CASCADE ON DELETE CASCADE,
            FOREIGN KEY(`groupKey`) REFERENCES `notification_groups`(`groupKey`)
                ON UPDATE CASCADE ON DELETE CASCADE
        )"""

        private val NOTIFICATION_INDEX_DDL = arrayOf(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_key` " +
                "ON `notifications` (`key`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_packageName` " +
                "ON `notifications` (`packageName`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_postTime` " +
                "ON `notifications` (`isDismissed`, `postTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_dismissTime` " +
                "ON `notifications` (`isDismissed`, `dismissTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_isOngoing_postTime` " +
                "ON `notifications` (`isDismissed`, `isOngoing`, `postTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isDismissed_dismissReason_dismissTime` " +
                "ON `notifications` (`isDismissed`, `dismissReason`, `dismissTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_packageName_isDismissed_postTime` " +
                "ON `notifications` (`packageName`, `isDismissed`, `postTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isPinned_postTime` " +
                "ON `notifications` (`isPinned`, `postTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_isRead_isDismissed` " +
                "ON `notifications` (`isRead`, `isDismissed`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_groupKey_postTime` " +
                "ON `notifications` (`groupKey`, `postTime`)",
            "CREATE INDEX IF NOT EXISTS `index_notifications_syncStatus` " +
                "ON `notifications` (`syncStatus`)",
        )

        private fun backfillOrphanApps(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                INSERT OR IGNORE INTO `apps` (
                    `packageName`, `appName`, `appIconUri`, `statusBarIconRes`,
                    `statusBarIconPackage`, `firstSeenTime`, `lastSeenTime`,
                    `syncStatus`, `lastSyncedAt`
                )
                SELECT n.`packageName`, MIN(n.`appName`), NULL, 0, NULL,
                       MIN(n.`postTime`), MAX(n.`postTime`), 'PENDING_UPLOAD', 0
                FROM `notifications` n
                LEFT JOIN `apps` a ON a.`packageName` = n.`packageName`
                WHERE a.`packageName` IS NULL
                GROUP BY n.`packageName`
                """.trimIndent()
            )
        }

        private fun backfillOrphanGroups(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                INSERT OR IGNORE INTO `notification_groups` (
                    `groupKey`, `packageName`, `appName`, `appIconUri`, `latestPostTime`,
                    `notificationCount`, `activeCount`, `isPinned`, `isDismissed`,
                    `summaryTitle`, `summaryText`, `lastUpdatedTime`
                )
                SELECT n.`groupKey`, MIN(n.`packageName`), MIN(n.`appName`), NULL,
                       MAX(n.`postTime`), COUNT(*),
                       SUM(CASE WHEN n.`isDismissed` = 0 THEN 1 ELSE 0 END),
                       0, 0, NULL, NULL, MAX(n.`postTime`)
                FROM `notifications` n
                LEFT JOIN `notification_groups` g ON g.`groupKey` = n.`groupKey`
                WHERE n.`groupKey` IS NOT NULL AND g.`groupKey` IS NULL
                GROUP BY n.`groupKey`
                """.trimIndent()
            )
        }

        private fun rebuildNotificationsTable(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `notifications_new`")
            db.execSQL(CREATE_NOTIFICATIONS_V21)
            db.execSQL(
                "INSERT INTO `notifications_new` ($NOTIFICATIONS_COLUMNS) " +
                    "SELECT $NOTIFICATIONS_COLUMNS FROM `notifications`"
            )
            db.execSQL("DROP TABLE `notifications`")
            db.execSQL("ALTER TABLE `notifications_new` RENAME TO `notifications`")
        }

        private fun recreateNotificationIndexes(db: SupportSQLiteDatabase) {
            NOTIFICATION_INDEX_DDL.forEach(db::execSQL)
        }

        private fun recreateFtsSyncTriggers(db: SupportSQLiteDatabase) {
            val columns = "`docid`, `title`, `content`, `appName`, `packageName`"
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notifications_fts_BEFORE_UPDATE " +
                    "BEFORE UPDATE ON `notifications` BEGIN DELETE FROM `notifications_fts` " +
                    "WHERE `docid`=OLD.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notifications_fts_BEFORE_DELETE " +
                    "BEFORE DELETE ON `notifications` BEGIN DELETE FROM `notifications_fts` " +
                    "WHERE `docid`=OLD.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notifications_fts_AFTER_UPDATE " +
                    "AFTER UPDATE ON `notifications` BEGIN INSERT INTO `notifications_fts`($columns) " +
                    "VALUES (NEW.`rowid`, NEW.`title`, NEW.`content`, NEW.`appName`, " +
                    "NEW.`packageName`); END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notifications_fts_AFTER_INSERT " +
                    "AFTER INSERT ON `notifications` BEGIN INSERT INTO `notifications_fts`($columns) " +
                    "VALUES (NEW.`rowid`, NEW.`title`, NEW.`content`, NEW.`appName`, " +
                    "NEW.`packageName`); END"
            )
        }

        private fun rebuildFtsIndex(db: SupportSQLiteDatabase) {
            if (!tableExists(db, "notifications_fts")) return
            db.execSQL("INSERT INTO `notifications_fts`(`notifications_fts`) VALUES('rebuild')")
        }

        private val allMigrations: Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
            MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
            MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
            MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21
        )

        private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
            val cursor = db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
                arrayOf(tableName)
            )
            return cursor.use { it.moveToFirst() }
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            val exists = db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                generateSequence { if (cursor.moveToNext()) cursor.getString(nameIndex) else null }
                    .any { it == columnName }
            }
            if (!exists) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        private fun migrateNotificationGroups(db: SupportSQLiteDatabase) {
            // 1. Ensure all notifications have non-null groupKey
            db.execSQL(
                "UPDATE `notifications` SET `groupKey` = `packageName` " +
                    "WHERE `groupKey` IS NULL OR `groupKey` = ''"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notifications_groupKey_postTime` " +
                    "ON `notifications` (`groupKey`, `postTime`)"
            )

            // 2. Create notification_groups table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notification_groups` (
                    `groupKey` TEXT NOT NULL,
                    `packageName` TEXT NOT NULL,
                    `appName` TEXT NOT NULL,
                    `appIconUri` TEXT,
                    `latestPostTime` INTEGER NOT NULL DEFAULT 0,
                    `notificationCount` INTEGER NOT NULL DEFAULT 0,
                    `activeCount` INTEGER NOT NULL DEFAULT 0,
                    `isPinned` INTEGER NOT NULL DEFAULT 0,
                    `isDismissed` INTEGER NOT NULL DEFAULT 0,
                    `summaryTitle` TEXT,
                    `summaryText` TEXT,
                    `lastUpdatedTime` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`groupKey`)
                )
                """.trimIndent()
            )

            // 3. Create indices on notification_groups
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notification_groups_latestPostTime` " +
                    "ON `notification_groups` (`latestPostTime`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notification_groups_packageName` " +
                    "ON `notification_groups` (`packageName`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notification_groups_isDismissed_latestPostTime` " +
                    "ON `notification_groups` (`isDismissed`, `latestPostTime`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notification_groups_isPinned_latestPostTime` " +
                    "ON `notification_groups` (`isPinned`, `latestPostTime`)"
            )

            // 4. Initial backfill of notification_groups from notifications table
            db.execSQL(
                """
                INSERT OR REPLACE INTO `notification_groups` (
                    `groupKey`, `packageName`, `appName`, `appIconUri`,
                    `latestPostTime`, `notificationCount`, `activeCount`,
                    `isPinned`, `isDismissed`, `summaryTitle`, `summaryText`, `lastUpdatedTime`
                )
                SELECT
                    COALESCE(`groupKey`, `packageName`) AS `groupKey`,
                    `packageName`,
                    `appName`,
                    `appIconUri`,
                    MAX(`postTime`) AS `latestPostTime`,
                    COUNT(*) AS `notificationCount`,
                    SUM(CASE WHEN `isDismissed` = 0 THEN 1 ELSE 0 END) AS `activeCount`,
                    MAX(CASE WHEN `isPinned` = 1 THEN 1 ELSE 0 END) AS `isPinned`,
                    CASE WHEN SUM(CASE WHEN `isDismissed` = 0 THEN 1 ELSE 0 END) = 0 THEN 1 ELSE 0 END AS `isDismissed`,
                    `title` AS `summaryTitle`,
                    `content` AS `summaryText`,
                    MAX(`lastUpdatedTime`) AS `lastUpdatedTime`
                FROM `notifications`
                WHERE `packageName` != ''
                GROUP BY COALESCE(`groupKey`, `packageName`)
                """.trimIndent()
            )
        }

        private fun createNotificationGroupTriggers(db: SupportSQLiteDatabase) {
            // 5. Triggers for auto-updating notification_groups on changes to notifications table
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS `trg_notifications_after_insert`
                AFTER INSERT ON `notifications`
                BEGIN
                    INSERT INTO `notification_groups` (
                        `groupKey`, `packageName`, `appName`, `appIconUri`,
                        `latestPostTime`, `notificationCount`, `activeCount`,
                        `isPinned`, `isDismissed`, `summaryTitle`, `summaryText`, `lastUpdatedTime`
                    ) VALUES (
                        COALESCE(NEW.`groupKey`, NEW.`packageName`),
                        NEW.`packageName`,
                        NEW.`appName`,
                        NEW.`appIconUri`,
                        NEW.`postTime`,
                        1,
                        CASE WHEN NEW.`isDismissed` = 0 THEN 1 ELSE 0 END,
                        NEW.`isPinned`,
                        NEW.`isDismissed`,
                        NEW.`title`,
                        NEW.`content`,
                        NEW.`lastUpdatedTime`
                    )
                    ON CONFLICT(`groupKey`) DO UPDATE SET
                        `packageName` = NEW.`packageName`,
                        `appName` = NEW.`appName`,
                        `appIconUri` = COALESCE(NEW.`appIconUri`, `notification_groups`.`appIconUri`),
                        `latestPostTime` = MAX(`notification_groups`.`latestPostTime`, NEW.`postTime`),
                        `notificationCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)),
                        `activeCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isDismissed` = 0),
                        `isPinned` = (SELECT CASE WHEN COUNT(*) > 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isPinned` = 1),
                        `isDismissed` = (SELECT CASE WHEN COUNT(*) = 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isDismissed` = 0),
                        `summaryTitle` = CASE WHEN NEW.`postTime` >= `notification_groups`.`latestPostTime`
                            THEN NEW.`title` ELSE `notification_groups`.`summaryTitle` END,
                        `summaryText` = CASE WHEN NEW.`postTime` >= `notification_groups`.`latestPostTime`
                            THEN NEW.`content` ELSE `notification_groups`.`summaryText` END,
                        `lastUpdatedTime` = MAX(`notification_groups`.`lastUpdatedTime`, NEW.`lastUpdatedTime`);
                END
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS `trg_notifications_after_update`
                AFTER UPDATE ON `notifications`
                BEGIN
                    UPDATE `notification_groups`
                    SET
                        `latestPostTime` = (SELECT COALESCE(MAX(`postTime`), 0) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)),
                        `notificationCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)),
                        `activeCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isDismissed` = 0),
                        `isPinned` = (SELECT CASE WHEN COUNT(*) > 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isPinned` = 1),
                        `isDismissed` = (SELECT CASE WHEN COUNT(*) = 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`)
                            AND `isDismissed` = 0),
                        `lastUpdatedTime` = (SELECT COALESCE(MAX(`lastUpdatedTime`), 0) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(NEW.`groupKey`, NEW.`packageName`))
                    WHERE `groupKey` = COALESCE(NEW.`groupKey`, NEW.`packageName`);
                END
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS `trg_notifications_after_delete`
                AFTER DELETE ON `notifications`
                BEGIN
                    UPDATE `notification_groups`
                    SET
                        `latestPostTime` = (SELECT COALESCE(MAX(`postTime`), 0) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(OLD.`groupKey`, OLD.`packageName`)),
                        `notificationCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(OLD.`groupKey`, OLD.`packageName`)),
                        `activeCount` = (SELECT COUNT(*) FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(OLD.`groupKey`, OLD.`packageName`)
                            AND `isDismissed` = 0),
                        `isPinned` = (SELECT CASE WHEN COUNT(*) > 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(OLD.`groupKey`, OLD.`packageName`)
                            AND `isPinned` = 1),
                        `isDismissed` = (SELECT CASE WHEN COUNT(*) = 0 THEN 1 ELSE 0 END FROM `notifications`
                            WHERE COALESCE(`groupKey`, `packageName`) = COALESCE(OLD.`groupKey`, OLD.`packageName`)
                            AND `isDismissed` = 0)
                    WHERE `groupKey` = COALESCE(OLD.`groupKey`, OLD.`packageName`);

                    DELETE FROM `notification_groups` WHERE `notificationCount` = 0;
                END
                """.trimIndent()
            )
        }

        private val DB_CALLBACK = object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                PRAGMA_TUNING.forEach { applyPragma(db, it) }
            }
        }

        /**
         * PRAGMAs that return a value throw from [SupportSQLiteDatabase.execSQL] with
         * "Queries can be performed using SQLiteDatabase query or rawQuery methods only".
         * Running them through a cursor both applies the setting and keeps one restricted
         * pragma from skipping every pragma after it.
         */
        private fun applyPragma(db: SupportSQLiteDatabase, pragma: String) {
            try {
                db.query(pragma).use { it.moveToFirst() }
            } catch (e: android.database.SQLException) {
                AppLogger.w("AppDatabase", "Skipping PRAGMA ${pragma.substringBefore('=')}: ${e.message}")
            }
        }

        fun setTestInstance(db: AppDatabase) {
            synchronized(this) {
                INSTANCE = db
                ceInstance = db
                ceProfileId = PreferencesRepository.DEFAULT_PROFILE_ID
            }
        }

        fun resetInstance() {
            synchronized(this) {
                INSTANCE?.close()
                deInstance?.close()
                ceInstance?.close()
                INSTANCE = null
                deInstance = null
                ceInstance = null
                ceProfileId = null
            }
        }

        fun getDeInstance(context: Context): AppDatabase = deInstance ?: synchronized(this) {
            deInstance ?: run {
                val appContext = context.applicationContext
                val deContext = if (appContext.isDeviceProtectedStorage) {
                    appContext
                } else {
                    appContext.createDeviceProtectedStorageContext()
                }
                Room
                    .databaseBuilder(deContext, AppDatabase::class.java, DE_DATABASE_NAME)
                    .apply {
                        EncryptedDatabaseFactory
                            .openHelperFactory(
                                deContext,
                                DE_DATABASE_NAME
                            )?.let(::openHelperFactory)
                        allMigrations.forEach { addMigrations(it) }
                    }.addCallback(DB_CALLBACK)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { deInstance = it }
            }
        }

        fun getCeInstance(context: Context): AppDatabase {
            val appContext = context.applicationContext
            val userManager = appContext.getSystemService(Context.USER_SERVICE) as? UserManager
            check(userManager == null || userManager.isUserUnlocked) { "Attempted CE access while device is locked!" }

            val profileId = PreferencesRepository.activeProfileId(appContext)
            return if (ceInstance != null && ceProfileId != profileId) {
                synchronized(this) {
                    ceInstance?.close()
                    ceInstance = null
                    INSTANCE = null
                    getCeInstance(appContext)
                }
            } else {
                ceInstance ?: synchronized(this) {
                    ceInstance ?: run {
                        val instance = buildCeInstance(appContext, profileId)
                        ceInstance = instance
                        ceProfileId = profileId
                        INSTANCE = instance
                        instance
                    }
                }
            }
        }

        /**
         * Extracted CE instance builder to satisfy detekt LongMethod rule on getCeInstance.
         */
        private fun buildCeInstance(appContext: Context, profileId: String): AppDatabase {
            val databaseName = databaseName(CE_DATABASE_NAME, profileId)
            val preferences = PreferencesRepository(appContext)
            val encryptionRequested =
                preferences.securityManager.dbEncrypted.value &&
                    preferences.securityManager.dbEncryptionMode.value != DbEncryptionMode.NONE
            val legacyPlaintextPending = MigrationRunner(appContext).preflight(databaseName).plaintextExists
            val consent = EncryptionMigrationConsent.get(appContext)
            val migrationState = if (
                encryptionRequested &&
                legacyPlaintextPending &&
                consent == EncryptionMigrationConsent.Decision.ACCEPTED
            ) {
                MigrationRunner(appContext).migrateLegacyDatabase(databaseName)
            } else {
                MigrationState.NOT_REQUIRED
            }
            when (migrationState) {
                MigrationState.NOT_REQUIRED, MigrationState.COMPLETE -> Unit
                else -> error("Legacy database migration did not complete safely")
            }
            val useEncryption = encryptionRequested &&
                (!legacyPlaintextPending || consent == EncryptionMigrationConsent.Decision.ACCEPTED)

            return Room
                .databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    databaseName
                ).apply {
                    if (useEncryption) {
                        EncryptedDatabaseFactory
                            .openHelperFactory(
                                appContext,
                                databaseName
                            )?.let(::openHelperFactory)
                    }
                    allMigrations.forEach { addMigrations(it) }
                }.addCallback(DB_CALLBACK)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }

        private fun databaseName(base: String, profileId: String): String =
            if (profileId == PreferencesRepository.DEFAULT_PROFILE_ID) base else "${base}_$profileId"

        fun getDatabase(context: Context): AppDatabase {
            val appContext = context.applicationContext
            DatabaseLockManager.requireUnlocked()
            val userManager = appContext.getSystemService(Context.USER_SERVICE) as? UserManager
            val isUnlocked = userManager?.isUserUnlocked ?: true
            return if (isUnlocked) {
                getCeInstance(appContext)
            } else {
                getDeInstance(appContext)
            }
        }

        fun migrateDeDatabaseFileToCe(context: Context): Boolean {
            val deContext = context.createDeviceProtectedStorageContext()
            deInstance?.close()
            deInstance = null
            return context.moveDatabaseFrom(deContext, DE_DATABASE_NAME)
        }
    }
}
