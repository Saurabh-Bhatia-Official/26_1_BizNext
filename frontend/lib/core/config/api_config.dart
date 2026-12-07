// lib/core/config/api_config.dart

class ApiConfig {
  ApiConfig._();

  static const String _rawBaseUrl = String.fromEnvironment(
    'BIZNEXT_API_BASE_URL',
    defaultValue: 'http://localhost:8082',
  );

  static String get baseUrl {
    var trimmed = _rawBaseUrl.trim();
    while (trimmed.endsWith('/')) {
      trimmed = trimmed.substring(0, trimmed.length - 1);
    }
    if (trimmed.endsWith('/api/customers')) {
      trimmed = trimmed.substring(0, trimmed.length - '/api/customers'.length);
    } else if (trimmed.endsWith('/api/suppliers')) {
      trimmed = trimmed.substring(0, trimmed.length - '/api/suppliers'.length);
    }
    return trimmed.isEmpty ? 'http://localhost:8082' : trimmed;
  }

  static String get customersBaseUrl {
    var trimmed = _rawBaseUrl.trim();
    while (trimmed.endsWith('/')) {
      trimmed = trimmed.substring(0, trimmed.length - 1);
    }
    if (trimmed.endsWith('/api/customers')) {
      return trimmed;
    }
    return '$baseUrl/api/customers';
  }

  static String get suppliersBaseUrl {
    var trimmed = _rawBaseUrl.trim();
    while (trimmed.endsWith('/')) {
      trimmed = trimmed.substring(0, trimmed.length - 1);
    }
    if (trimmed.endsWith('/api/suppliers')) {
      return trimmed;
    }
    return '$baseUrl/api/suppliers';
  }
}
