import 'dart:convert';

import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:http/http.dart' as http;

class AuthToken {
  final String value;
  final DateTime expiresAt;

  const AuthToken({required this.value, required this.expiresAt});
}

class AuthApiService {
  static const Duration _timeout = Duration(seconds: 15);

  Future<AuthToken> register(String email, String password) {
    return _request('register', 201, (headers) {
      return http.post(
        _url('/api/auth/register'),
        headers: headers,
        body: jsonEncode({'email': email, 'password': password}),
      );
    });
  }

  Future<AuthToken> login(String email, String password) {
    return _request('login', 200, (headers) {
      return http.post(
        _url('/api/auth/login'),
        headers: headers,
        body: jsonEncode({'email': email, 'password': password}),
      );
    });
  }

  Future<AuthToken> changePassword({
    required String token,
    required String currentPassword,
    required String newPassword,
  }) {
    return _request('changePassword', 200, (headers) {
      return http.put(
        _url('/api/me/password'),
        headers: {...headers, 'Authorization': 'Bearer $token'},
        body: jsonEncode({'currentPassword': currentPassword, 'newPassword': newPassword}),
      );
    });
  }

  Future<AuthToken> _request(
    String operation,
    int expectedStatus,
    Future<http.Response> Function(Map<String, String> headers) send,
  ) async {
    final response = await send({'Content-Type': 'application/json'}).timeout(_timeout);
    if (response.statusCode != expectedStatus) {
      throw ApiException.fromResponse(operation, response);
    }
    final body = jsonDecode(response.body) as Map<String, dynamic>;
    return AuthToken(
      value: body['token'] as String,
      expiresAt: DateTime.parse(body['expiresAt'] as String),
    );
  }

  Uri _url(String path) => Uri.parse('${ApiService.baseUrl}$path');
}
