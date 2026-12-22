import 'dart:convert';

import 'package:http/http.dart' as http;

class ApiException implements Exception {
  static const String loginRequired = 'LOGIN_REQUIRED';
  static const String emailNotConfirmed = 'EMAIL_NOT_CONFIRMED';
  static const String emailUnavailable = 'EMAIL_UNAVAILABLE';
  static const String featureDisabled = 'FEATURE_DISABLED';
  static const String productAlreadyInList = 'PRODUCT_ALREADY_IN_LIST';
  static const String productNotFound = 'PRODUCT_NOT_FOUND';
  static const String productLimitExceeded = 'PRODUCT_LIMIT_EXCEEDED';
  static const String productNameRequired = 'PRODUCT_NAME_REQUIRED';

  final String message;
  final int? statusCode;
  final String? code;

  ApiException(this.message, {this.statusCode, this.code});

  factory ApiException.fromResponse(String operation, http.Response response) {
    return ApiException(
      '$operation failed with status: ${response.statusCode}',
      statusCode: response.statusCode,
      code: _readCode(response.body),
    );
  }

  static String? _readCode(String body) {
    try {
      final decoded = jsonDecode(body);
      final code = decoded is Map<String, dynamic> ? decoded['code'] : null;
      return code is String ? code : null;
    } on FormatException {
      return null;
    }
  }

  @override
  String toString() => 'ApiException: $message';
}
