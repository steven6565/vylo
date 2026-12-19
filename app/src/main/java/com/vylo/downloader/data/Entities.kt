package com.vylo.downloader.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.vylo.core.DownloadStatus
import com.vylo.core.MediaCategory
import com.vylo.core.Platform

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val downloadUrl: String,
    val title: String,
    val fileName: String,
    val relativePath: String,
    val contentUri: String?,
    val mimeType: String,
    val extension: String,
    val platform: String = Platform.DIRECT_MEDIA.name,
    val category: String = MediaCategory.VIDEOS.name,
    val creatorName: String?,
    val thumbnailUrl: String?,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String? = null,
    val supportsResume: Boolean = false,
    val qualityLabel: String? = null,
    val durationSeconds: Long? = null,
    val eTag: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val isEngineTask: Boolean = false,
    val engineFormatSelector: String? = null,
    val engineMergeFormat: String? = null,
    val engineExtractAudio: String? = null,
    val engineAudioKbps: Int? = null
)

@Entity(tableName = "analysis_history")
data class AnalysisHistoryEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val title: String,
    val platform: String,
    val creatorName: String?,
    val thumbnailUrl: String?,
    val caption: String?,
    val hashtagsJoined: String?,
    val analyzedAt: Long = System.currentTimeMillis()
)
