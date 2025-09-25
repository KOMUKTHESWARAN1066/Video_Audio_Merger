package com.Elasolutions.video_audio_merger

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

object VideoAudioMerger {
    private const val TAG = "VideoAudioMerger"
    private const val BUFFER_SIZE = 1024 * 1024 // 1MB buffer

    fun merge(
            videoPath: String,
            audioPath: String,
            outputDir: String,
            onProgress: (Int) -> Unit,
            onComplete: (String?) -> Unit
    ) {
        val videoFile = File(videoPath)
        val audioFile = File(audioPath)
        if (!videoFile.exists() || !audioFile.exists()) {
            Log.e(TAG, "Video or audio file not found.")
            onComplete(null)
            return
        }

        val outputPath = "$outputDir/${videoFile.nameWithoutExtension}_merged.mp4"

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        videoExtractor.setDataSource(videoPath)
        audioExtractor.setDataSource(audioPath)

        val muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val videoTrackIndex = selectTrack(videoExtractor, "video/")
        val audioTrackIndex = selectTrack(audioExtractor, "audio/")

        if (videoTrackIndex < 0 || audioTrackIndex < 0) {
            Log.e(TAG, "No valid video or audio track found.")
            onComplete(null)
            return
        }

        videoExtractor.selectTrack(videoTrackIndex)
        audioExtractor.selectTrack(audioTrackIndex)
        val videoFormat = videoExtractor.getTrackFormat(videoTrackIndex)
        val audioFormat = audioExtractor.getTrackFormat(audioTrackIndex)

        val muxerVideoTrack = muxer.addTrack(videoFormat)
        val muxerAudioTrack = muxer.addTrack(audioFormat)
        muxer.start()

        copyTrackData(videoExtractor, muxer, muxerVideoTrack, onProgress)
        copyTrackData(audioExtractor, muxer, muxerAudioTrack, onProgress)

        muxer.stop()
        muxer.release()
        videoExtractor.release()
        audioExtractor.release()

        onComplete(outputPath)
    }

    private fun selectTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith(mimePrefix)) {
                return i
            }
        }
        return -1
    }

    private fun copyTrackData(
            extractor: MediaExtractor,
            muxer: MediaMuxer,
            trackIndex: Int,
            onProgress: (Int) -> Unit
    ) {
        val buffer = ByteBuffer.allocate(BUFFER_SIZE)
        val bufferInfo = android.media.MediaCodec.BufferInfo()
        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        var totalSize = extractor.sampleSize.toLong()
        var processedSize = 0L

        while (true) {
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(buffer, 0)
            if (bufferInfo.size < 0) break
            bufferInfo.presentationTimeUs = extractor.sampleTime
            bufferInfo.flags = extractor.sampleFlags
            muxer.writeSampleData(trackIndex, buffer, bufferInfo)
            processedSize += bufferInfo.size

            val progress = ((processedSize.toDouble() / totalSize.toDouble()) * 100).toInt()
            onProgress(progress)

            extractor.advance()
        }
    }
}
