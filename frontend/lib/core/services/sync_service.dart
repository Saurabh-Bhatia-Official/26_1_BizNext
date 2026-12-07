import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';
import '../config/api_config.dart';
import '../constants/app_constants.dart';
import '../database/database_helper.dart';
import '../security/token_service.dart';

class SyncService {
  final DatabaseHelper _db = DatabaseHelper.instance;
  static String get _baseUrl => ApiConfig.baseUrl;

  Timer? _syncTimer;
  bool _isSyncing = false;

  Future<bool> _isOfflineMode() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      return prefs.getString(AppConstants.prefSyncMode) == 'offline';
    } catch (_) {
      return false;
    }
  }

  void startAutoSync([String? token]) {
    _syncTimer?.cancel();
    // Auto-sync every 60 seconds when online sync mode is active
    _syncTimer = Timer.periodic(const Duration(seconds: 60), (timer) async {
      if (await _isOfflineMode()) return;
      final t = token ?? await TokenService.instance.getActiveToken();
      if (t != null && t.isNotEmpty) {
        syncNow(t);
      }
    });
  }

  void stopAutoSync() {
    _syncTimer?.cancel();
    _syncTimer = null;
  }

  Future<void> syncNow([String? token]) async {
    if (_isSyncing) return;
    if (await _isOfflineMode()) return;
    _isSyncing = true;

    try {
      final effectiveToken = token ?? await TokenService.instance.getActiveToken();
      if (effectiveToken == null || effectiveToken.isEmpty) return;

      await pushLocalChanges(effectiveToken);
      await pullRemoteChanges(effectiveToken);
    } catch (e) {
      final errStr = e.toString();
      if (!errStr.contains("Failed to fetch") && !errStr.contains("Connection refused") && !errStr.contains("SocketException")) {
        if (kDebugMode) print("Sync failed: $e");
      }
    } finally {
      _isSyncing = false;
    }
  }

  Future<void> pushLocalChanges([String? token]) async {
    if (await _isOfflineMode()) return;
    final effectiveToken = token ?? await TokenService.instance.getActiveToken();
    if (effectiveToken == null || effectiveToken.isEmpty) return;

    final queueItems = await _db.queryAll('sync_queue', orderBy: 'id ASC', limit: 100);
    if (queueItems.isEmpty) return;

    final headers = {
      "Content-Type": "application/json",
      "Authorization": "Bearer $effectiveToken",
    };

    for (final item in queueItems) {
      final queueId = (item['id'] as num?)?.toInt();
      final tableName = item['table_name']?.toString() ?? '';
      final recordId = (item['record_id'] as num?)?.toInt();
      final operation = item['operation']?.toString().toUpperCase() ?? '';
      Map<String, dynamic> payload = {};
      if (item['payload'] != null) {
        try {
          payload = jsonDecode(item['payload'] as String);
        } catch (_) {}
      }

      if (tableName == 'accounts' && payload.isNotEmpty) {
        if (payload['account_number'] != null && payload['account_token'] == null) {
          payload['account_token'] = AccountTokenManager.tokenizeAccount(
            payload['account_number'].toString(),
            businessId: (payload['business_id'] as num?)?.toInt(),
          );
        }
      }

      if (queueId == null) continue;

      try {
        http.Response? response;
        if (tableName == AppConstants.tblCustomers) {
          final businessId = (payload['business_id'] as num?)?.toInt() ?? await _db.getActiveBusinessId() ?? 1;
          final uri = operation == 'INSERT'
              ? Uri.parse(ApiConfig.customersBaseUrl)
              : Uri.parse('${ApiConfig.customersBaseUrl}/$recordId')
                  .replace(queryParameters: operation == 'DELETE' ? {'businessId': '$businessId'} : null);
          if (operation == 'DELETE' && recordId != null) {
            response = await http.delete(uri, headers: headers).timeout(const Duration(seconds: 5));
          } else if (operation == 'UPDATE' && recordId != null) {
            response = await http.put(
              uri,
              headers: headers,
              body: jsonEncode({
                'businessId': businessId,
                'name': payload['name'] ?? '',
                'phone': payload['phone'] ?? '',
                'email': payload['email'] ?? '',
                'address': payload['address'] ?? '',
                'gstNumber': payload['gst_number'] ?? '',
                'customerTypeId': payload['customer_type_id'],
                'balance': (payload['balance'] as num?)?.toDouble() ?? 0.0,
                'loyaltyPoints': (payload['loyalty_points'] as num?)?.toDouble() ?? 0.0,
              }),
            ).timeout(const Duration(seconds: 5));
          } else if (operation == 'INSERT') {
            response = await http.post(
              uri,
              headers: headers,
              body: jsonEncode({
                'businessId': businessId,
                'name': payload['name'] ?? '',
                'phone': payload['phone'] ?? '',
                'email': payload['email'] ?? '',
                'address': payload['address'] ?? '',
                'gstNumber': payload['gst_number'] ?? '',
                'customerTypeId': payload['customer_type_id'],
                'balance': (payload['balance'] as num?)?.toDouble() ?? 0.0,
                'loyaltyPoints': (payload['loyalty_points'] as num?)?.toDouble() ?? 0.0,
              }),
            ).timeout(const Duration(seconds: 5));
          }
        } else if (tableName == AppConstants.tblSuppliers) {
          final businessId = (payload['business_id'] as num?)?.toInt() ?? await _db.getActiveBusinessId() ?? 1;
          if (operation == 'DELETE' && recordId != null) {
            response = await http.delete(
              Uri.parse('${ApiConfig.suppliersBaseUrl}/$recordId').replace(queryParameters: {'businessId': '$businessId'}),
              headers: headers,
            ).timeout(const Duration(seconds: 5));
          } else if (operation == 'UPDATE' && recordId != null) {
            response = await http.put(
              Uri.parse('${ApiConfig.suppliersBaseUrl}/$recordId').replace(queryParameters: {'businessId': '$businessId'}),
              headers: headers,
              body: jsonEncode({
                'businessId': businessId,
                'name': payload['name'] ?? '',
                'phone': payload['phone'] ?? '',
                'email': payload['email'] ?? '',
                'address': payload['address'] ?? '',
                'gstNumber': payload['gst_number'] ?? '',
                'balance': (payload['balance'] as num?)?.toDouble() ?? 0.0,
                'active': (payload['is_active'] as num?)?.toInt() != 0,
              }),
            ).timeout(const Duration(seconds: 5));
          } else if (operation == 'INSERT') {
            response = await http.post(
              Uri.parse(ApiConfig.suppliersBaseUrl),
              headers: headers,
              body: jsonEncode({
                'businessId': businessId,
                'name': payload['name'] ?? '',
                'phone': payload['phone'] ?? '',
                'email': payload['email'] ?? '',
                'address': payload['address'] ?? '',
                'gstNumber': payload['gst_number'] ?? '',
                'balance': (payload['balance'] as num?)?.toDouble() ?? 0.0,
                'active': (payload['is_active'] as num?)?.toInt() != 0,
              }),
            ).timeout(const Duration(seconds: 5));
          }
        }

        if (response != null && response.statusCode >= 200 && response.statusCode < 300) {
          await _db.delete('sync_queue', queueId);
        }
      } catch (e) {
        final errStr = e.toString();
        if (!errStr.contains("Failed to fetch") && !errStr.contains("Connection refused") && !errStr.contains("SocketException")) {
          if (kDebugMode) print("Push synchronization error for $tableName#$recordId: $e");
        }
      }
    }
  }

  Future<void> pullRemoteChanges([String? token]) async {
    if (await _isOfflineMode()) return;
    final effectiveToken = token ?? await TokenService.instance.getActiveToken();
    if (effectiveToken == null || effectiveToken.isEmpty) return;

    final businessId = await _db.getActiveBusinessId();
    if (businessId == null || businessId <= 0) return;

    final headers = {"Authorization": "Bearer $effectiveToken"};

    try {
      final supplierResp = await http.get(
        Uri.parse(ApiConfig.suppliersBaseUrl).replace(queryParameters: {'businessId': '$businessId'}),
        headers: headers,
      ).timeout(const Duration(seconds: 5));

      if (supplierResp.statusCode == 200) {
        final decoded = jsonDecode(supplierResp.body);
        if (decoded is List) {
          for (final raw in decoded.whereType<Map<String, dynamic>>()) {
            await _db.upsertLocalRecord(AppConstants.tblSuppliers, {
              'id': raw['id'],
              'business_id': raw['businessId'] ?? businessId,
              'name': raw['name'] ?? '',
              'phone': raw['phone'],
              'email': raw['email'],
              'address': raw['address'],
              'gst_number': raw['gstNumber'],
              'balance': (raw['balance'] as num?)?.toDouble() ?? 0.0,
              'is_active': (raw['active'] as bool? ?? true) ? 1 : 0,
              'created_at': raw['createdAt']?.toString() ?? DateTime.now().toIso8601String(),
            });
          }
        }
      }
    } catch (e) {
      final errStr = e.toString();
      if (!errStr.contains("Failed to fetch") && !errStr.contains("Connection refused") && !errStr.contains("SocketException")) {
        if (kDebugMode) print("Pull sync error for suppliers on $_baseUrl: $e");
      }
    }
  }
}
