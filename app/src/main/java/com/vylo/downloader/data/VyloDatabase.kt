package com.vylo.downloader.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DownloadEntity::class, AnalysisHistoryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class VyloDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun analysisHistoryDao(): AnalysisHistoryDao

    companion object {
        // Zero-data-loss migration preserving all v1.0.0–v1.3.0 user download history!
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN isEngineTask INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN engineFormatSelector TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN engineMergeFormat TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN engineExtractAudio TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN engineAudioKbps INTEGER")
            }
        }
    }
}
