package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RecordingEntity::class,
        BookmarkEntity::class,
        TranscriptEntity::class,
        NoteTemplateEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class VoxProDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun noteTemplateDao(): NoteTemplateDao

    companion object {
        @Volatile
        private var INSTANCE: VoxProDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `recordingId` INTEGER NOT NULL,
                        `templateId` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `providerLabel` TEXT NOT NULL,
                        `isPlaceholder` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`recordingId`) REFERENCES `recordings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_note_templates_recordingId_templateId` ON `note_templates` (`recordingId`, `templateId`)"
                )
            }
        }

        fun getInstance(context: Context): VoxProDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoxProDatabase::class.java,
                    "voxpro.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
