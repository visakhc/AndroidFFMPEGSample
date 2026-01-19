package com.vk.conv.utils

import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.SessionState
import java.io.File

object FFmpegExecutor {
    private const val TAG = "FFmpegExecutor"

    fun getVideoDuration(path: String): Double {
        val mediaInfo = FFprobeKit.getMediaInformation(path)
        val durationStr = mediaInfo.mediaInformation.duration
        return try {
            durationStr.toDouble()
        } catch (e: Exception) {
            0.0
        }
    }

    fun convertImage(inputFile: File, outputFile: File): Boolean {
        // -q:v 2 (high quality) to 31 (lowest quality). 
        // Requirement: <= 5 MB.
        var qv = 2
        while (qv <= 31) {
            // -map_metadata -1 strips EXIF
            val cmd = "-y -i \"${inputFile.absolutePath}\" -vf \"scale=min(1920\\,iw):-1\" -q:v $qv -map_metadata -1 \"${outputFile.absolutePath}\""
            val session = FFmpegKit.execute(cmd)
            if (ReturnCode.isSuccess(session.returnCode)) {
                 if (outputFile.exists() && outputFile.length() <= 5 * 1024 * 1024) {
                     return true
                 }
            } else {
                Log.e(TAG, "Image conversion failed: ${session.failStackTrace}")
                return false
            }
            qv += 5 // Increase compression
        }
        return false 
    }

    fun convertVideo(
        inputFile: File, 
        outputFile: File, 
        cacheDir: File,
        onProgress: (Int) -> Unit
    ): Boolean {
        // 1. Get Duration
        val duration = getVideoDuration(inputFile.absolutePath)
        if (duration < 1.0) {
            Log.e(TAG, "Video too short: $duration")
            return false
        }

        // 2. Calculate Bitrate for 50MB target (50MB = 400 Mbits)
        val targetSizeBytes = 50 * 1024 * 1024L
        val targetSizeBits = targetSizeBytes * 8L
        val audioBitrate = 128 * 1000 // 128 kbps
        val totalAvailableBitrate = targetSizeBits / duration
        var videoBitrate = (totalAvailableBitrate - audioBitrate).toLong()
        
        // Safety clamps
        if (videoBitrate < 100000) videoBitrate = 100000 // Min 100kbps
        
        val passLogFile = File(cacheDir, "ffmpeg2pass-${System.currentTimeMillis()}")
        val passLogPrefix = passLogFile.absolutePath

        // 3. Pass 1
        // -r 29 (Max frame rate)
        // -vf scale='min(1920,iw)':-2 (Max res 1920x1080, maintain aspect, div by 2)
        val pass1Cmd = "-y -i \"${inputFile.absolutePath}\" -c:v mpeg4 -b:v $videoBitrate -r 29 -vf \"scale=min(1920\\,iw):-2\" -pass 1 -passlogfile \"$passLogPrefix\" -an -f null /dev/null"
        
        Log.d(TAG, "Starting Pass 1: $pass1Cmd")
        val session1 = FFmpegKit.execute(pass1Cmd)
        
        if (!ReturnCode.isSuccess(session1.returnCode)) {
             Log.e(TAG, "Pass 1 failed: ${session1.failStackTrace}")
             return false
        }

        // 4. Pass 2
        // -pix_fmt yuv420p
        // -movflags +faststart
        val pass2Cmd = "-y -i \"${inputFile.absolutePath}\" -c:v mpeg4 -b:v $videoBitrate -r 29 -vf \"scale=min(1920\\,iw):-2\" -pix_fmt yuv420p -pass 2 -passlogfile \"$passLogPrefix\" -c:a aac -b:a 128k -movflags +faststart \"${outputFile.absolutePath}\""
        
        Log.d(TAG, "Starting Pass 2: $pass2Cmd")
        
        val latch = java.util.concurrent.CountDownLatch(1)
        var finalSession: com.arthenica.ffmpegkit.FFmpegSession? = null

        val session2 = FFmpegKit.executeAsync(pass2Cmd, 
            { session -> 
                finalSession = session
                latch.countDown()
            }, 
            { log -> }, 
            { statistics ->
                val timeInMüllis = statistics.time
                if (duration > 0) {
                    val progress = ((timeInMüllis / 1000.0) / duration * 100).toInt()
                    onProgress(progress.coerceIn(0, 100))
                }
            }
        )
        
        try {
            latch.await()
        } catch (e: InterruptedException) {
            FFmpegKit.cancel()
            return false
        }

        // Cleanup log files
        File("${passLogPrefix}-0.log").delete()
        File("${passLogPrefix}-0.log.mbtree").delete()

        return finalSession?.let { ReturnCode.isSuccess(it.returnCode) } ?: false
    }
    
    fun cancelAll() {
        FFmpegKit.cancel()
    }
}
