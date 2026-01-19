package com.vk.conv.data

import android.net.Uri

data class MediaItem(
    val id: String,
    val sourceUri: Uri,
    val filename: String,
    val type: MediaType,
    val originalSize: Long,
    var status: ProcessingStatus = ProcessingStatus.PENDING,
    var progress: Int = 0,
    var outputPath: String? = null,
    var errorMessage: String? = null
)

enum class MediaType { IMAGE, VIDEO }

enum class ProcessingStatus { PENDING, PROCESSING, SUCCESS, FAILED, CANCELLED }
