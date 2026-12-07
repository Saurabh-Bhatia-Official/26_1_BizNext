import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/config/api_config.dart';
import '../../../core/security/token_service.dart';
import '../models/supplier_model.dart';

class SupplierHttpException implements Exception {
  final String message;
  final int statusCode;
  final Map<String, String> fieldErrors;

  const SupplierHttpException(
    this.message,
    this.statusCode, {
    this.fieldErrors = const {},
  });

  @override
  String toString() => message;
}

class SupplierHttpService {
  static const Duration _timeout = Duration(seconds: 4);

  static String get baseUrl => ApiConfig.suppliersBaseUrl;

  static Future<Map<String, String>> _headers() async {
    final token = await TokenService.instance.getActiveToken();
    return {
      'Content-Type': 'application/json',
      if (token != null && token.isNotEmpty) 'Authorization': 'Bearer $token',
    };
  }

  static Future<List<SupplierModel>> getSuppliers({
    required int businessId,
    bool includeInactive = false,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse(baseUrl).replace(queryParameters: {
        'businessId': '$businessId',
        'includeInactive': '$includeInactive',
      });
      final response = await activeClient.get(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body);
      if (decoded is! List) {
        throw const FormatException('Unexpected supplier list response.');
      }
      return decoded
          .whereType<Map<String, dynamic>>()
          .map((item) => _supplierFromJson(item, businessId: businessId))
          .toList();
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<SupplierModel?> getSupplierById({
    required int supplierId,
    required int businessId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/$supplierId').replace(queryParameters: {'businessId': '$businessId'});
      final response = await activeClient.get(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body);
      if (decoded is Map<String, dynamic>) {
        return _supplierFromJson(decoded, businessId: businessId);
      }
      return null;
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<SupplierModel> createSupplier(
    SupplierModel supplier, {
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse(baseUrl);
      final response = await activeClient
          .post(uri, headers: await _headers(), body: jsonEncode(_toRequestJson(supplier)))
          .timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body) as Map<String, dynamic>;
      return _supplierFromJson(decoded, businessId: supplier.businessId, localTemplate: supplier);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<SupplierModel> updateSupplier(
    SupplierModel supplier, {
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/${supplier.id}').replace(
        queryParameters: {'businessId': '${supplier.businessId}'},
      );
      final response = await activeClient
          .put(uri, headers: await _headers(), body: jsonEncode(_toRequestJson(supplier)))
          .timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body) as Map<String, dynamic>;
      return _supplierFromJson(decoded, businessId: supplier.businessId, localTemplate: supplier);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<void> deleteSupplier({
    required int supplierId,
    required int businessId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/$supplierId').replace(queryParameters: {'businessId': '$businessId'});
      final response = await activeClient.delete(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Map<String, dynamic> _toRequestJson(SupplierModel supplier) {
    return {
      'businessId': supplier.businessId,
      'name': supplier.name.trim(),
      'phone': (supplier.phone ?? '').trim(),
      'email': (supplier.email ?? '').trim(),
      'address': (supplier.address ?? '').trim(),
      'gstNumber': (supplier.gstNumber ?? '').trim(),
      'balance': supplier.balance,
      'active': supplier.isActive,
    };
  }

  static SupplierModel _supplierFromJson(
    Map<String, dynamic> map, {
    required int businessId,
    SupplierModel? localTemplate,
  }) {
    return SupplierModel(
      id: (map['id'] as num?)?.toInt() ?? localTemplate?.id,
      businessId: (map['businessId'] as num?)?.toInt() ?? businessId,
      name: (map['name'] as String?) ?? localTemplate?.name ?? '',
      companyName: localTemplate?.companyName,
      phone: map['phone'] as String?,
      email: map['email'] as String?,
      address: map['address'] as String?,
      state: localTemplate?.state,
      gstNumber: map['gstNumber'] as String?,
      pan: localTemplate?.pan,
      contactPerson: localTemplate?.contactPerson,
      paymentTerms: localTemplate?.paymentTerms,
      creditLimit: localTemplate?.creditLimit ?? 0,
      openingBalance: localTemplate?.openingBalance ?? (map['balance'] as num?)?.toDouble() ?? 0.0,
      balance: (map['balance'] as num?)?.toDouble() ?? 0.0,
      bankDetails: localTemplate?.bankDetails,
      notes: localTemplate?.notes,
      isActive: map['active'] as bool? ?? true,
      createdAt: map['createdAt'] != null
          ? DateTime.tryParse(map['createdAt'].toString()) ?? DateTime.now()
          : DateTime.now(),
    );
  }

  static void _throwIfError(http.Response response) {
    if (response.statusCode >= 400) {
      var message = 'Supplier request failed.';
      final fieldErrors = <String, String>{};
      try {
        final decoded = jsonDecode(response.body);
        if (decoded is Map) {
          if (decoded['fieldErrors'] is Map) {
            (decoded['fieldErrors'] as Map).forEach((k, v) {
              fieldErrors[k.toString()] = v.toString();
            });
          }
          if (decoded['error'] != null) message = decoded['error'].toString();
          if (decoded['message'] != null && decoded['message'].toString().trim().isNotEmpty) {
            message = decoded['message'].toString();
          }
          if (fieldErrors.isNotEmpty && message == 'Validation failed for one or more fields.') {
            message = fieldErrors.values.first;
          }
        }
      } catch (_) {}
      throw SupplierHttpException(message, response.statusCode, fieldErrors: fieldErrors);
    }
  }
}
