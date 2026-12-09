import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../config/api_config.dart';
import '../security/token_service.dart';

class MediaUploadException implements Exception {
  final String message;

  const MediaUploadException(this.message);

  @override
  String toString() => message;
}

class MediaUploadService {
  static const Duration _timeout = Duration(seconds: 10);
  static const String _cloudName = String.fromEnvironment('CLOUDINARY_CLOUD_NAME');
  static const String _uploadPreset = String.fromEnvironment('CLOUDINARY_UPLOAD_PRESET');

  static bool get hasDirectCloudinaryConfig =>
      _cloudName.trim().isNotEmpty && _uploadPreset.trim().isNotEmpty;

  static bool get isConfigured =>
      hasDirectCloudinaryConfig || ApiConfig.baseUrl.isNotEmpty;

  static bool isRemoteUrl(String? path) {
    final normalized = path?.trim().toLowerCase() ?? '';
    return normalized.startsWith('https://') || normalized.startsWith('http://');
  }

  static Future<String> uploadMedia(
    String localPath, {
    bool throwOnError = false,
    http.Client? client,
  }) async {
    final trimmedPath = localPath.trim();
    if (trimmedPath.isEmpty || isRemoteUrl(trimmedPath)) {
      return localPath;
    }

    if (!kIsWeb && !File(trimmedPath).existsSync()) {
      if (throwOnError) {
        throw const MediaUploadException('Selected media file could not be found.');
      }
      return localPath;
    }

    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      if (hasDirectCloudinaryConfig) {
        return await _uploadToCloudinaryPreset(trimmedPath, activeClient);
      }
      return await _uploadViaBackend(trimmedPath, activeClient);
    } on MediaUploadException {
      if (throwOnError) rethrow;
      return localPath;
    } on SocketException catch (e) {
      if (throwOnError) {
        throw MediaUploadException('Media upload network error: ${e.message}');
      }
      return localPath;
    } on TimeoutException {
      if (throwOnError) {
        throw const MediaUploadException('Media upload timed out.');
      }
      return localPath;
    } on http.ClientException catch (e) {
      if (throwOnError) {
        throw MediaUploadException('Media upload failed: ${e.message}');
      }
      return localPath;
    } finally {
      if (ownsClient) {
        activeClient.close();
      }
    }
  }

  static Future<String> _uploadToCloudinaryPreset(
    String localPath,
    http.Client client,
  ) async {
    final uri = Uri.parse(
      'https://api.cloudinary.com/v1_1/${_cloudName.trim()}/image/upload',
    );
    final request = http.MultipartRequest('POST', uri)
      ..fields['upload_preset'] = _uploadPreset.trim()
      ..files.add(await http.MultipartFile.fromPath('file', localPath));

    final streamed = await client.send(request).timeout(_timeout);
    final body = await streamed.stream.bytesToString().timeout(_timeout);
    final decoded = _tryDecodeMap(body);

    if (streamed.statusCode < 200 || streamed.statusCode >= 300) {
      final msg = decoded?['error']?['message']?.toString() ??
          'Cloudinary upload failed (${streamed.statusCode}).';
      throw MediaUploadException(msg);
    }

    final secureUrl = decoded?['secure_url']?.toString() ?? '';
    if (!isRemoteUrl(secureUrl)) {
      throw const MediaUploadException('Cloudinary did not return a valid URL.');
    }
    return secureUrl;
  }

  static Future<String> _uploadViaBackend(
    String localPath,
    http.Client client,
  ) async {
    final uri = Uri.parse('${ApiConfig.baseUrl}/api/media/upload');
    final request = http.MultipartRequest('POST', uri);
    final token = await TokenService.instance.getActiveToken();
    if (token != null && token.isNotEmpty) {
      request.headers['Authorization'] = 'Bearer $token';
    }
    request.files.add(await http.MultipartFile.fromPath('file', localPath));

    final streamed = await client.send(request).timeout(_timeout);
    final body = await streamed.stream.bytesToString().timeout(_timeout);
    final decoded = _tryDecodeMap(body);

    if (streamed.statusCode < 200 || streamed.statusCode >= 300) {
      final msg = decoded?['message']?.toString() ??
          'Backend media upload failed (${streamed.statusCode}).';
      throw MediaUploadException(msg);
    }

    final url = decoded?['url']?.toString() ?? '';
    if (!isRemoteUrl(url)) {
      throw const MediaUploadException('Backend did not return a valid media URL.');
    }
    return url;
  }

  static Map<String, dynamic>? _tryDecodeMap(String body) {
    if (body.trim().isEmpty) return null;
    try {
      final parsed = jsonDecode(body);
      return parsed is Map<String, dynamic> ? parsed : null;
    } catch (_) {
      return null;
    }
  }
}
