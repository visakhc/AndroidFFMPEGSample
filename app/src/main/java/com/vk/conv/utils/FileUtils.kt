package com.vk.conv.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.vk.conv.data.MediaType
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object FileUtils {
    const val MAX_FILE_SIZE = 100 * 1024 * 1024L // 100 MB

    fun getFileName(context: Context, uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) result = it.getString(index)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result ?: "unknown_file"
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        var size: Long = -1
        if (uri.scheme == "content") {
            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val index = it.getColumnIndex(OpenableColumns.SIZE)
                        if (index >= 0) size = it.getLong(index)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return size
    }

    fun copyUriToCache(context: Context, uri: Uri, fileName: String): File? {
        return try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri) ?: return null
            val file = File(context.cacheDir, "temp_" + System.currentTimeMillis() + "_" + fileName)
            val outputStream = FileOutputStream(file)
            inputStream?.copyTo(outputStream)
            inputStream?.close()
            outputStream.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun getMediaType(context: Context, uri: Uri): MediaType? {
         val mimeType = context.contentResolver.getType(uri)
         return when {
            mimeType?.startsWith("video/") == true -> MediaType.VIDEO
            mimeType?.startsWith("image/") == true -> MediaType.IMAGE
            else -> null
        }
    }
}