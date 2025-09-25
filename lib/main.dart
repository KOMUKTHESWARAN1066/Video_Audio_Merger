import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:file_picker/file_picker.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';
import 'package:permission_handler/permission_handler.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  MobileAds.instance.initialize();
  runApp(MaterialApp(home: MergeScreen(), debugShowCheckedModeBanner: false));
}

class MergeScreen extends StatefulWidget {
  const MergeScreen({super.key});

  @override
  State<MergeScreen> createState() => _MergeScreenState();
}

class _MergeScreenState extends State<MergeScreen> {
  static const platform = MethodChannel('com.Elasolutions.video_audio_merger/merge');
  final EventChannel _progressChannel = EventChannel('VideoAudioMerge');
  final EventChannel _audioProgressChannel = EventChannel(
    'audioConversionProgress',
  );
  final EventChannel _videoProgressChannel = EventChannel(
    'videoConversionProgress',
  );

  double _progress = 0.0;
  String _statusMessage = "Select files to merge";
  String? _videoPath;
  String? _audioPath;
  bool _isProcessing = false;
  String? _outputPath;

  @override
  void initState() {
    super.initState();
    _loadAds();
    getStoragePermissions(); // <-- add this line
    _audioProgressChannel.receiveBroadcastStream().listen((event) {
      setState(() {
        _statusMessage = "Converting audio... ${event}%";
        _progress = event / 100;
      });
    });

    // Listen to video progress
    _videoProgressChannel.receiveBroadcastStream().listen((event) {
      setState(() {
        _statusMessage = "Converting video... ${event}%";
        _progress = event / 100;
      });
    });

    // Existing merge progress listener
    _progressChannel.receiveBroadcastStream().listen((event) {
      setState(() {
        _statusMessage = "Merging... ${event}%";
        _progress = event / 100;
      });
    });
  }

  BannerAd? _topAd, _bottomAd;

  void _loadAds() {
    _topAd = _createBannerAd('ca-app-pub-8460686868873539/1219343200');
    _bottomAd = _createBannerAd('ca-app-pub-8460686868873539/7026203655');
  }

  BannerAd _createBannerAd(String adUnitId) {
    return BannerAd(
      adUnitId: adUnitId,
      size: AdSize.banner,
      request: const AdRequest(),
      listener: BannerAdListener(
        onAdLoaded: (_) => setState(() {}),
        onAdFailedToLoad: (ad, err) => ad.dispose(),
      ),
    )..load();
  }

  Future<void> requestPermissions() async {
    final status = await Permission.storage.request();
    if (!status.isGranted) {
      setState(() => _statusMessage = "Storage permission required");
    }
  }

  Future<String?> _convertFile(String path, String methodName) async {
    try {
      return await platform.invokeMethod<String>(methodName, {
        'inputPath': path,
      });
    } on PlatformException catch (e) {
      setState(() => _statusMessage = "Error: ${e.message}");
      return null;
    }
  }

  Future<void> _pickFile(bool isVideo) async {
    try {
      FilePickerResult? result = await FilePicker.platform.pickFiles(
        type: FileType.any,
      );

      if (result != null && result.files.single.path != null) {
        String pickedPath = result.files.single.path!;
        String extension = pickedPath.toLowerCase();

        // Validate based on file type
        if (isVideo) {
          if (!extension.endsWith('.mp4') &&
              !extension.endsWith('.mov') &&
              !extension.endsWith('.webm')) {
            setState(
              () =>
                  _statusMessage =
                      "Please select a valid video file (.mp4, .mov, .webm)",
            );
            return;
          }
          setState(() {
            _videoPath = pickedPath;
            _statusMessage = "Video file selected";
          });
        } else {
          if (!extension.endsWith('.mp3') &&
              !extension.endsWith('.aac') &&
              !extension.endsWith('.wav') &&
              !extension.endsWith('.m4a') &&
              !extension.endsWith('.mp4')) {
            setState(
              () =>
                  _statusMessage =
                      "Please select a valid audio file (.mp3, .aac, .wav, .m4a, .mp4)",
            );
            return;
          }
          setState(() {
            _audioPath = pickedPath;
            _statusMessage = "Audio file selected";
          });
        }
      } else {
        setState(() => _statusMessage = "No file selected");
      }
    } catch (e) {
      setState(() => _statusMessage = "Pick error: ${e.toString()}");
    }
  }

  bool _checkFormat(String? path, String requiredExtension) {
    return path?.toLowerCase().endsWith(requiredExtension) ?? false;
  }

  Future<void> getStoragePermissions() async {
    final status = await Permission.storage.status;
    if (!status.isGranted) {
      final result = await Permission.storage.request();
      if (result.isGranted) {
        setState(() => _statusMessage = "Storage permission granted");
      } else if (result.isDenied) {
        setState(() => _statusMessage = "Storage permission denied");
      } else if (result.isPermanentlyDenied) {
        setState(() => _statusMessage = "Enable permission in settings");
        await openAppSettings();
      }
    }
  }

  Future<void> mergeFiles() async {
    if (_videoPath == null || _audioPath == null) {
      setState(() => _statusMessage = "Select both files first!");
      return;
    }

    String? outputDir = await FilePicker.platform.getDirectoryPath();
    if (outputDir == null) {
      setState(() => _statusMessage = "Output directory not selected");
      return;
    }

    setState(() => _isProcessing = true);

    // Convert video if needed
    String? finalVideoPath = _videoPath;
    if (!_checkFormat(_videoPath, '.mp4')) {
      setState(() => _statusMessage = "Converting video to MP4...");
      finalVideoPath = await _convertFile(_videoPath!, 'convertVideo');
      if (finalVideoPath == null) return;
    }

    // Convert audio if needed
    String? finalAudioPath = _audioPath;
    if (!_checkFormat(_audioPath, '.mp3')) {
      setState(() => _statusMessage = "Converting audio to MP3...");
      finalAudioPath = await _convertFile(_audioPath!, 'convertAudio');
      if (finalAudioPath == null) return;
    }

    // Perform merging
    try {
      setState(() {
        _statusMessage = "Merging files...";
        _progress = 0.0;
      });

      final result = await platform.invokeMethod('VideoAudioMerger', {
        'videoPath': finalVideoPath,
        'audioPath': finalAudioPath,
        'outputDir': outputDir, // Pass the selected directory
      });

      setState(() {
        _statusMessage = "Merge completed!";
        _outputPath = result as String?;
        _progress = 1.0;
      });
    } // Inside mergeFiles():
    catch (e) {
      setState(() {
        _statusMessage = "Merge failed: ${e.toString()}";
        _progress = 0.0; // Reset progress
      });
    } finally {
      setState(() => _isProcessing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Video/Audio Merger')),
      body: Column(
        children: [
          if (_topAd != null)
            Container(
              width: double.infinity,
              alignment: Alignment.center,
              height: _topAd!.size.height.toDouble(),
              child: AdWidget(ad: _topAd!),
            ),
          // Updated build() method snippet:
          Expanded(
            child: Padding(
              padding: const EdgeInsets.all(16.0),
              child: Column(
                children: [
                  _buildFileSelector('Video File', _videoPath, true),
                  const SizedBox(height: 20),
                  _buildFileSelector('Audio File', _audioPath, false),
                  const SizedBox(height: 30),
                  ElevatedButton(
                    onPressed: _isProcessing ? null : mergeFiles,
                    child: Text(
                      _isProcessing ? 'Processing...' : 'Start Merging',
                    ),
                  ),
                  const SizedBox(height: 20),
                  // Progress widgets here
                  LinearProgressIndicator(value: _progress),
                  Text(_statusMessage),
                  if (_outputPath != null) Text("Output: $_outputPath"),
                ],
              ),
            ),
          ),
          // Bottom Ad
          if (_bottomAd != null)
            Container(
              width: double.infinity,
              alignment: Alignment.center,
              height: _bottomAd!.size.height.toDouble(),
              child: AdWidget(ad: _bottomAd!),
            ),
        ],
      ),
    );
  }

  Widget _buildFileSelector(String label, String? path, bool isVideo) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(12.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('$label (${isVideo ? 'MP4' : 'MP3'})'),
            const SizedBox(height: 10),
            Row(
              children: [
                ElevatedButton(
                  onPressed: _isProcessing ? null : () => _pickFile(isVideo),
                  child: Text(path == null ? 'Select File' : 'Change File'),
                ),
                const SizedBox(width: 15),
                Expanded(
                  child: Text(
                    path ?? 'No file selected',
                    style: TextStyle(
                      color: path == null ? Colors.red : null,
                      fontStyle: path == null ? FontStyle.italic : null,
                    ),
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
