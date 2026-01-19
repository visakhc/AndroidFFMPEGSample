package com.vk.conv.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vk.conv.data.MediaItem
import com.vk.conv.data.MediaRepository
import com.vk.conv.data.ProcessingStatus
import com.vk.conv.service.ConversionService
import com.vk.conv.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.io.FileInputStream
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val mediaItems: StateFlow<List<MediaItem>> = MediaRepository.mediaItems
    
    fun addMedia(uris: List<Uri>) {
        val context = getApplication<Application>()
        val newItems = uris.mapNotNull { uri ->
             val size = FileUtils.getFileSize(context, uri)
             if (size > FileUtils.MAX_FILE_SIZE) {
                 // Should notify user about reject, currently silent as per architecture
                 Log.e("MainViewModel", "File too large: $size")
                 return@mapNotNull null 
             }
             
             val type = FileUtils.getMediaType(context, uri) ?: return@mapNotNull null
             val name = FileUtils.getFileName(context, uri)
             
             // Take persistable permission if needed? SAF temporary permission is usually enough for immediate copy,
             // but if we queue it, we might lose it?
             // Prompt says "Persist URI permission only when required".
             // We copy to cache in service. Pass URI. Service might start later.
             // Ideally we take persistable permission.
             try {
                val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
             } catch (e: Exception) {
                 // Might fail if not supported or not needed
             }

             MediaItem(
                 id = UUID.randomUUID().toString(),
                 sourceUri = uri,
                 filename = name,
                 type = type,
                 originalSize = size
             )
        }
        MediaRepository.addItems(newItems)
    }

    fun startConversion() {
        val context = getApplication<Application>()
        val intent = Intent(context, ConversionService::class.java)
        intent.action = ConversionService.ACTION_START
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun cancelConversion() {
         val context = getApplication<Application>()
         val intent = Intent(context, ConversionService::class.java)
         intent.action = ConversionService.ACTION_STOP
         context.startService(intent) // stop via command
    }

    fun exportFiles(treeUri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val items = mediaItems.value.filter { it.status == ProcessingStatus.SUCCESS && it.outputPath != null }
            var successCount = 0
            var failCount = 0
            
            val targetDir = DocumentFile.fromTreeUri(context, treeUri)
            if (targetDir == null || !targetDir.isDirectory) {
                onResult("Invalid directory")
                return@launch
            }

            items.forEach { item ->
                val sourceFile = File(item.outputPath!!)
                if (sourceFile.exists()) {
                    try {
                        val mime = if (item.filename.endsWith(".mp4")) "video/mp4" else "image/jpeg"
                        val newFile = targetDir.createFile(mime, "converted_" + item.filename)
                        if (newFile != null) {
                            val outStream = context.contentResolver.openOutputStream(newFile.uri)
                            val inStream = FileInputStream(sourceFile)
                            if (outStream != null) {
                                inStream.copyTo(outStream)
                                inStream.close()
                                outStream.close()
                                successCount++
                                
                                // Clean up cache after export? Prompt says "Clean up cache files automatically after successful export"
                                sourceFile.delete()
                                // Update status? Or just done.
                            } else {
                                failCount++
                            }
                        } else {
                            failCount++
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        failCount++
                    }
                }
            }
            onResult("Exported: $successCount, Failed: $failCount")
        }
    }
}
