import 'dart:convert';
import 'dart:io';

import 'package:biz_next/core/services/media_upload_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  test('MediaUploadService detects configuration and remote URLs accurately', () {
    expect(MediaUploadService.isConfigured, isTrue);
    expect(MediaUploadService.isRemoteUrl('https://res.cloudinary.com/demo/image/upload/a.jpg'), isTrue);
    expect(MediaUploadService.isRemoteUrl('http://localhost:8082/uploads/a.png'), isTrue);
    expect(MediaUploadService.isRemoteUrl('/storage/emulated/0/a.png'), isFalse);
    expect(MediaUploadService.isRemoteUrl(null), isFalse);
  });

  test('MediaUploadService uploads local image to backend /api/media/upload and returns remote URL', () async {
    final tempDir = await Directory.systemTemp.createTemp('biznext_media_test_');
    final tempFile = File('${tempDir.path}${Platform.pathSeparator}sample.png');
    await tempFile.writeAsBytes([137, 80, 78, 71, 13, 10, 26, 10]);

    try {
      final mockClient = MockClient.streaming((request, bodyStream) async {
        expect(request.method, 'POST');
        expect(request.url.path, '/api/media/upload');
        await bodyStream.drain<void>();
        final payload = utf8.encode(jsonEncode({
          'url': 'https://res.cloudinary.com/demo/image/upload/v1/biznext/products/test.png',
          'publicId': 'biznext/products/test',
        }));
        return http.StreamedResponse(Stream.value(payload), 201);
      });

      final uploadedUrl = await MediaUploadService.uploadMedia(
        tempFile.path,
        throwOnError: true,
        client: mockClient,
      );
      expect(uploadedUrl, 'https://res.cloudinary.com/demo/image/upload/v1/biznext/products/test.png');
    } finally {
      await tempDir.delete(recursive: true);
    }
  });

  test('MediaUploadService returns localPath on offline failure unless throwOnError is true', () async {
    final tempDir = await Directory.systemTemp.createTemp('biznext_media_offline_');
    final tempFile = File('${tempDir.path}${Platform.pathSeparator}sample.png');
    await tempFile.writeAsBytes([137, 80, 78, 71, 13, 10, 26, 10]);

    try {
      final offlineClient = MockClient.streaming((_, __) async {
        throw const SocketException('Connection refused');
      });

      final fallback = await MediaUploadService.uploadMedia(
        tempFile.path,
        client: offlineClient,
      );
      expect(fallback, tempFile.path);

      await expectLater(
        MediaUploadService.uploadMedia(
          tempFile.path,
          throwOnError: true,
          client: offlineClient,
        ),
        throwsA(isA<MediaUploadException>()),
      );
    } finally {
      await tempDir.delete(recursive: true);
    }
  });
}
