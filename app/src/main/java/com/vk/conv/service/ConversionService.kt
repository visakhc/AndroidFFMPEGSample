package com.vk.conv.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.vk.conv.R
import com.vk.conv.data.MediaRepository
import com.vk.conv.data.MediaItem
import com.vk.conv.data.MediaType
import com.vk.conv.data.ProcessingStatus
import com.vk.conv.utils.FFmpegExecutor
import com.vk.conv.utils.FileUtils
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.coroutineContext

class ConversionService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var isRunning = false
    private var currentExecutionJob: Job? = null

    companion object {
        const val CHANNEL_ID = "conversion_channel"
        const val NOTIFICATION_ID = 1
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startProcessing()
            ACTION_STOP -> stopProcessing()
        }
        return START_STICKY
    }

    private fun startProcessing() {
        if (isRunning) return
        isRunning = true
        
        val notification = createNotification("Starting conversion...", 0, true)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Mandatoy type for Android 14+ / targetSDK 34+
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        currentExecutionJob = serviceScope.launch {
            try {
                processQueue()
            } catch (e: CancellationException) {
                // Stopped
            } finally {
                isRunning = false
                stopSelf()
            }
        }
    }

    private suspend fun processQueue() {
        while (currentCoroutineContext().isActive) {
            val item = MediaRepository.getNextPending() ?: break
            
            MediaRepository.updateStatus(item.id, ProcessingStatus.PROCESSING)
            updateNotification("Processing ${item.filename}", 0)

            val result = processItem(item)
            
            if (!result) {
                MediaRepository.updateStatus(item.id, ProcessingStatus.FAILED, 0, "Conversion failed")
            }
            // outputPath is already updated inside processItem for SUCCESS!
        }
        updateNotification("Queue finished", 100, false)
    }

    private fun processItem(item: MediaItem): Boolean {
        // 1. Copy to cache
        updateNotification("Preparing ${item.filename}...", 0)
        val inputFile = FileUtils.copyUriToCache(this, item.sourceUri, item.filename)
        if (inputFile == null || !inputFile.exists()) {
             return false
        }

        // 2. Prepare output path
        val nameWithoutExt = inputFile.nameWithoutExtension
        val ext = if (item.type == MediaType.VIDEO) ".mp4" else ".jpg"
        val outputFile = File(cacheDir, "out_${System.currentTimeMillis()}_$nameWithoutExt$ext")

        // 3. Convert
        val result = if (item.type == MediaType.VIDEO) {
            FFmpegExecutor.convertVideo(inputFile, outputFile, cacheDir) { progress ->
                MediaRepository.updateStatus(item.id, ProcessingStatus.PROCESSING, progress)
                updateNotification("Processing ${item.filename}", progress)
            }
        } else {
            updateNotification("Processing Image...", 0)
            FFmpegExecutor.convertImage(inputFile, outputFile)
        }
        
        // 4. Update Reference
        if (result) {
            MediaRepository.updateStatus(item.id, ProcessingStatus.SUCCESS, 100, output = outputFile.absolutePath)
        }

        // Cleanup input cache immediately, output kept for export
        inputFile.delete()

        return result
    }

    private fun stopProcessing() {
        isRunning = false
        FFmpegExecutor.cancelAll()
        currentExecutionJob?.cancel()
        stopSelf()
    }

    private fun updateNotification(text: String, progress: Int, indeterminate: Boolean = false) {
        val notification = createNotification(text, progress, indeterminate)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotification(text: String, progress: Int, indeterminate: Boolean = false): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Media Conversion")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setProgress(100, progress, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Conversion Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
