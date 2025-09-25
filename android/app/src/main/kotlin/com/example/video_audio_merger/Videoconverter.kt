// Updated VideoConverter.kt
package com.Elasolutions.video_audio_merger

import android.media.MediaMetadataRetriever
import android.os.Environment
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File

object VideoConverter {
    private const val TAG = "VideoConverter"

    fun convertToMp4(inputPath: String, onProgress: (Int) -> Unit, onComplete: (String?) -> Unit) {
        val inputFile = File(inputPath)
        if (!inputFile.exists()) {
            Log.e(TAG, "Input file not found: $inputPath")
            onComplete(null)
            return
        }

        // Get video duration for progress calculation
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(inputPath)
        val duration =
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
                        ?: 0
        retriever.release()

        val downloadsDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outputPath = File(downloadsDir, "${inputFile.nameWithoutExtension}.mp4").absolutePath

        val command = "-i \"$inputPath\" -c:v libx264 -c:a aac \"$outputPath\""

        FFmpegKit.executeAsync(
                command,
                { session ->
                    if (ReturnCode.isSuccess(session.returnCode)) {
                        onComplete(outputPath)
                    } else {
                        onComplete(null)
                    }
                },
                null,
                { stats ->
                    if (duration > 0) {
                        val progress = (stats.time.toDouble() / duration * 100).toInt()
                        onProgress(progress.coerceIn(0, 100))
                    }
                }
        )
    }
}
