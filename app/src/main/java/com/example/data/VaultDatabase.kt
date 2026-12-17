package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VaultMessageEntity::class,
        StorageLocationEntity::class,
        AsymmetricKeyEntity::class,
        SecureNoteEntity::class,
        TotpAccountEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun storageLocationDao(): StorageLocationDao
    abstract fun asymmetricKeyDao(): AsymmetricKeyDao
    abstract fun noteDao(): NoteDao
    abstract fun totpDao(): TotpDao

    companion object {
        @Volatile
        private var INSTANCE: VaultDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `storage_locations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `storageType` TEXT NOT NULL,
                        `treeUri` TEXT NOT NULL,
                        `displayPath` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `vault_messages` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vault_messages` ADD COLUMN `expiresAt` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `vault_messages` ADD COLUMN `isDecoy` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `vault_messages` ADD COLUMN `burnAfterReading` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `asymmetric_keys` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `publicKeyArmored` TEXT NOT NULL,
                        `privateKeyBase64` TEXT,
                        `isOwnIdentity` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `secure_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `noteType` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `tags` TEXT NOT NULL,
                        `encryptedBody` TEXT NOT NULL,
                        `encryptedAttachmentsJson` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isLockedWithPassphrase` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `totp_accounts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `issuer` TEXT NOT NULL,
                        `accountName` TEXT NOT NULL,
                        `encryptedSecretBase32` TEXT NOT NULL,
                        `algorithm` TEXT NOT NULL,
                        `digits` INTEGER NOT NULL,
                        `periodSeconds` INTEGER NOT NULL,
                        `isHotp` INTEGER NOT NULL,
                        `counter` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `colorTag` TEXT NOT NULL DEFAULT 'DEFAULT'")
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `pageStyle` TEXT NOT NULL DEFAULT 'PLAIN'")
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `isStarred` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `trashedAt` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `secure_notes` ADD COLUMN `sketchJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): VaultDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VaultDatabase::class.java,
                    "ciphervault.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
