package com.Elasolutions.video_audio_merger

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

object AudioConverter {
    private const val TAG = "AudioConverter"
    private const val OUTPUT_FORMAT = "audio/mpeg" // MP3 format
    private const val BIT_RATE = 128000 // 128 kbps
    private const val SAMPLE_RATE = 44100

    fun convertToMp3(inputPath: String): String? {
        val inputFile = File(inputPath)
        if (!inputFile.exists()) {
            Log.e(TAG, "Input file not found: $inputPath")
            return null
        }

        val downloadsDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outputPath = File(downloadsDir, "${inputFile.nameWithoutExtension}.mp3").absolutePath

        val extractor = MediaExtractor()
        extractor.setDataSource(inputPath)

        val trackIndex = selectAudioTrack(extractor)
        if (trackIndex < 0) {
            Log.e(TAG, "No valid audio track found")
            return null
        }

        extractor.selectTrack(trackIndex)
        val format = extractor.getTrackFormat(trackIndex)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        val muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val audioTrackIndex = muxer.addTrack(format)
        muxer.start()

        val bufferInfo = MediaCodec.BufferInfo()
        val buffer = ByteBuffer.allocate(4096)

        while (true) {
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(buffer, 0)
            if (bufferInfo.size < 0) break

            bufferInfo.presentationTimeUs = extractor.sampleTime
            bufferInfo.flags = extractor.sampleFlags
            muxer.writeSampleData(audioTrackIndex, buffer, bufferInfo)
            extractor.advance()
        }

        muxer.stop()
        muxer.release()
        extractor.release()
        codec.stop()
        codec.release()

        return outputPath
    }

    private fun selectAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) {
                return i
            }
        }
        return -1
    }
}
