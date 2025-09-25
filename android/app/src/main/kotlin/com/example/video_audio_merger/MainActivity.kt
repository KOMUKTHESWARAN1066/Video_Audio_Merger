package com.Elasolutions.video_audio_merger

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val methodChannelName = "com.Elasolutions.video_audio_merger/merge"
    private var mergeEventSink: EventChannel.EventSink? = null
    private var audioConversionEventSink: EventChannel.EventSink? = null
    // Add these in MainActivity.kt
    private var videoConversionEventSink: EventChannel.EventSink? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        // Add new EventChannel for video progress
        EventChannel(flutterEngine.dartExecutor, "videoConversionProgress")
                .setStreamHandler(
                        object : EventChannel.StreamHandler {
                            override fun onListen(args: Any?, events: EventChannel.EventSink?) {
                                videoConversionEventSink = events
                            }
                            override fun onCancel(args: Any?) {
                                videoConversionEventSink = null
                            }
                        }
                )

        // Setup Event Channels
        EventChannel(flutterEngine.dartExecutor, "VideoAudioMerge")
                .setStreamHandler(
                        object : EventChannel.StreamHandler {
                            override fun onListen(args: Any?, events: EventChannel.EventSink?) {
                                mergeEventSink = events
                            }
                            override fun onCancel(args: Any?) {
                                mergeEventSink = null
                            }
                        }
                )

        EventChannel(flutterEngine.dartExecutor, "audioConversionProgress")
                .setStreamHandler(
                        object : EventChannel.StreamHandler {
                            override fun onListen(args: Any?, events: EventChannel.EventSink?) {
                                audioConversionEventSink = events
                            }
                            override fun onCancel(args: Any?) {
                                audioConversionEventSink = null
                            }
                        }
                )

        // Setup Method Channel
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, methodChannelName)
                .setMethodCallHandler { call, result ->
                    when (call.method) {
                        "convertAudio" -> {
                            val audioPath = call.argument<String>("inputPath")
                            if (audioPath == null) {
                                result.error("INVALID_ARGUMENT", "audioPath is null", null)
                                return@setMethodCallHandler
                            }
                            Thread {
                                        try {
                                            val convertedPath =
                                                    AudioConverter.convertToMp3(audioPath)
                                            runOnUiThread {
                                                result.success(convertedPath ?: "CONVERSION_FAILED")
                                            }
                                        } catch (e: Exception) {
                                            runOnUiThread {
                                                result.error("CONVERSION_ERROR", e.message, null)
                                            }
                                        }
                                    }
                                    .start()
                        }
                        "convertVideo" -> {
                            val videoPath = call.argument<String>("inputPath")
                            if (videoPath == null) {
                                result.error("INVALID_ARGUMENT", "videoPath is null", null)
                                return@setMethodCallHandler
                            }
                            Thread {
                                        try {
                                            // In the "convertVideo" handler:
                                            VideoConverter.convertToMp4(
                                                    videoPath,
                                                    onProgress = { progress ->
                                                        runOnUiThread {
                                                            videoConversionEventSink?.success(
                                                                    progress
                                                            )
                                                        }
                                                    },
                                                    onComplete = { convertedPath ->
                                                        runOnUiThread {
                                                            if (convertedPath != null) {
                                                                result.success(convertedPath)
                                                            } else {
                                                                result.error(
                                                                        "CONVERSION_ERROR",
                                                                        "Video conversion failed",
                                                                        null
                                                                )
                                                            }
                                                        }
                                                    }
                                            )
                                        } catch (e: Exception) {
                                            runOnUiThread {
                                                result.error("CONVERSION_ERROR", e.message, null)
                                            }
                                        }
                                    }
                                    .start()
                        }
                        // In the "VideoAudioMerger" handler:
                        "VideoAudioMerger" -> {
                            val videoPath = call.argument<String>("videoPath")
                            val audioPath = call.argument<String>("audioPath")
                            val outputDir = call.argument<String>("outputDir")

                            // Add null-check for outputDir
                            if (videoPath == null || audioPath == null || outputDir == null) {
                                result.error(
                                        "INVALID_ARGUMENT",
                                        "videoPath, audioPath, or outputDir is null",
                                        null
                                )
                                return@setMethodCallHandler
                            }

                            Thread {
                                        VideoAudioMerger.merge(
                                                videoPath,
                                                audioPath,
                                                outputDir, // Now guaranteed non-null
                                                onProgress = { progress ->
                                                    runOnUiThread {
                                                        mergeEventSink?.success(progress)
                                                    }
                                                },
                                                onComplete = { outputPath ->
                                                    runOnUiThread {
                                                        if (outputPath != null) {
                                                            result.success(outputPath)
                                                        } else {
                                                            result.error(
                                                                    "MERGE_FAILED",
                                                                    "Merge failed",
                                                                    null
                                                            )
                                                        }
                                                    }
                                                }
                                        )
                                    }
                                    .start()
                        }
                        else -> result.notImplemented()
                    }
                }
    }
}
