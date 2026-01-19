package com.vk.conv.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object MediaRepository {
    private val _mediaItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val mediaItems: StateFlow<List<MediaItem>> = _mediaItems.asStateFlow()

    fun addItems(items: List<MediaItem>) {
        val current = _mediaItems.value.toMutableList()
        current.addAll(items)
        _mediaItems.value = current
    }

    fun updateStatus(id: String, status: ProcessingStatus, progress: Int = 0, errorMessage: String? = null, output: String? = null) {
        val current = _mediaItems.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index != -1) {
            val item = current[index]
            current[index] = item.copy(
                status = status,
                progress = progress,
                errorMessage = errorMessage,
                outputPath = output // Keep previous if null? No, explicit update.
            )
            _mediaItems.value = current
        }
    }

    fun getItem(id: String): MediaItem? {
        return _mediaItems.value.find { it.id == id }
    }
    
    fun getNextPending(): MediaItem? {
        return _mediaItems.value.find { it.status == ProcessingStatus.PENDING }
    }
    
    fun clearAll() {
        _mediaItems.value = emptyList()
    }
}
