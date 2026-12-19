package com.vylo.downloader.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadEntity::class, AnalysisHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VyloDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun analysisHistoryDao(): AnalysisHistoryDao
}
