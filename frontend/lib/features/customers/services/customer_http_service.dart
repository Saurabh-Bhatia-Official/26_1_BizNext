import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/config/api_config.dart';
import '../../../core/security/token_service.dart';
import '../models/customer_model.dart';

class CustomerHttpException implements Exception {
  final String message;
  final int statusCode;
  final Map<String, String> fieldErrors;

  const CustomerHttpException(
    this.message,
    this.statusCode, {
    this.fieldErrors = const {},
  });

  @override
  String toString() => message;
}

class CustomerHttpService {
  static const Duration _timeout = Duration(seconds: 4);

  static String get baseUrl => ApiConfig.customersBaseUrl;

  static Future<Map<String, String>> _headers() async {
    final token = await TokenService.instance.getActiveToken();
    return {
      'Content-Type': 'application/json',
      if (token != null && token.isNotEmpty) 'Authorization': 'Bearer $token',
    };
  }

  static Future<List<CustomerModel>> getCustomers({
    required int businessId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final customers = await _getPaged(
        Uri.parse(baseUrl).replace(queryParameters: {
          'businessId': '$businessId',
          'size': '200',
        }),
        client: activeClient,
      );
      return _listFromJson(customers, businessId: businessId);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<CustomerModel?> getCustomerById({
    required int customerId,
    required int businessId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/$customerId').replace(queryParameters: {'businessId': '$businessId'});
      final response = await activeClient.get(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body);
      if (decoded is Map<String, dynamic>) {
        return _customerFromJson(decoded, businessId: businessId);
      }
      return null;
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<List<CustomerModel>> searchCustomers({
    required int businessId,
    required String query,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/search').replace(queryParameters: {
        'businessId': '$businessId',
        'q': query,
        'size': '200',
      });
      return _listFromJson(await _getPaged(uri, client: activeClient), businessId: businessId);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<List<CustomerModel>> filterCustomers({
    required int businessId,
    String? name,
    String? phone,
    String? email,
    int? customerTypeId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final params = <String, String>{'businessId': businessId.toString()};
      if (name != null && name.trim().isNotEmpty) params['name'] = name.trim();
      if (phone != null && phone.trim().isNotEmpty) params['phone'] = phone.trim();
      if (email != null && email.trim().isNotEmpty) params['email'] = email.trim();
      if (customerTypeId != null) params['customerTypeId'] = customerTypeId.toString();
      params['size'] = '200';

      final uri = Uri.parse('$baseUrl/filter').replace(queryParameters: params);
      return _listFromJson(await _getPaged(uri, client: activeClient), businessId: businessId);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<CustomerModel> createCustomer(
    CustomerModel customer, {
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse(baseUrl);
      final body = jsonEncode(_toRequestJson(customer));

      final response = await activeClient.post(uri, headers: await _headers(), body: body).timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body) as Map<String, dynamic>;
      return _customerFromJson(decoded, businessId: customer.businessId);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<CustomerModel> updateCustomer(
    CustomerModel customer, {
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/${customer.id}');
      final body = jsonEncode(_toRequestJson(customer));

      final response = await activeClient.put(uri, headers: await _headers(), body: body).timeout(_timeout);
      _throwIfError(response);

      final decoded = jsonDecode(response.body) as Map<String, dynamic>;
      return _customerFromJson(decoded, businessId: customer.businessId);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Future<void> deleteCustomer({
    required int customerId,
    required int businessId,
    http.Client? client,
  }) async {
    final activeClient = client ?? http.Client();
    final ownsClient = client == null;
    try {
      final uri = Uri.parse('$baseUrl/$customerId').replace(queryParameters: {'businessId': '$businessId'});
      final response = await activeClient.delete(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);
    } finally {
      if (ownsClient) activeClient.close();
    }
  }

  static Map<String, dynamic> _toRequestJson(CustomerModel customer) {
    return {
      'businessId': customer.businessId,
      'name': customer.name.trim(),
      'phone': (customer.phone ?? '').trim(),
      'email': (customer.email ?? '').trim(),
      'address': (customer.address ?? '').trim(),
      'gstNumber': (customer.gstNumber ?? '').trim(),
      'customerTypeId': customer.customerTypeId,
      'balance': customer.balance,
      'loyaltyPoints': customer.loyaltyPoints,
    };
  }

  static List<CustomerModel> _listFromJson(List<dynamic> decoded, {required int businessId}) {
    return decoded
        .map((item) => _customerFromJson(item as Map<String, dynamic>, businessId: businessId))
        .toList();
  }

  static CustomerModel _customerFromJson(Map<String, dynamic> map, {required int businessId}) {
    return CustomerModel(
      id: (map['id'] as num?)?.toInt(),
      businessId: (map['businessId'] as num?)?.toInt() ?? businessId,
      name: map['name'] as String? ?? '',
      phone: map['phone'] as String?,
      email: map['email'] as String?,
      address: map['address'] as String?,
      gstNumber: map['gstNumber'] as String?,
      customerTypeId: (map['customerTypeId'] as num?)?.toInt(),
      balance: (map['balance'] as num?)?.toDouble() ?? 0.0,
      loyaltyPoints: (map['loyaltyPoints'] as num?)?.toDouble() ?? 0.0,
      createdAt: map['createdAt'] != null
          ? DateTime.tryParse(map['createdAt'].toString()) ?? DateTime.now()
          : DateTime.now(),
    );
  }

  static Future<List<dynamic>> _getPaged(
    Uri firstPageUri, {
    required http.Client client,
  }) async {
    final items = <dynamic>[];
    var page = 0;
    while (true) {
      final uri = firstPageUri.replace(queryParameters: {
        ...firstPageUri.queryParameters,
        'page': '$page',
      });
      final response = await client.get(uri, headers: await _headers()).timeout(_timeout);
      _throwIfError(response);
      final decoded = jsonDecode(response.body);
      if (decoded is List) return decoded;
      if (decoded is! Map<String, dynamic> || decoded['content'] is! List) {
        throw const FormatException('Unexpected paginated customer response.');
      }
      items.addAll(decoded['content'] as List<dynamic>);
      if (decoded['last'] == true || (decoded['totalPages'] as int? ?? 0) <= page + 1) {
        return items;
      }
      page++;
    }
  }

  static void _throwIfError(http.Response response) {
    if (response.statusCode >= 400) {
      var message = 'Customer request failed.';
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
      throw CustomerHttpException(message, response.statusCode, fieldErrors: fieldErrors);
    }
  }
}
