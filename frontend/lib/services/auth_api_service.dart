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

  Future<AuthToken?> register(String email, String password) async {
    final response = await _post('/api/auth/register', {'email': email, 'password': password});
    if (response.statusCode == 202) return null;
    return _readToken('register', response, 201);
  }

  Future<bool> accountEmailsEnabled() async {
    final response = await http.get(_url('/api/auth/options')).timeout(_timeout);
    if (response.statusCode == 404) return false;
    _requireStatus('accountEmailsEnabled', response, 200);
    final body = jsonDecode(response.body) as Map<String, dynamic>;
    return body['accountEmailsEnabled'] == true;
  }

  Future<AuthToken> confirmRegistration(String email, String code) async {
    final response = await _post('/api/auth/register/confirm', {'email': email, 'code': code});
    return _readToken('confirmRegistration', response, 201);
  }

  Future<void> resendRegistration(String email) async {
    final response = await _post('/api/auth/register/resend', {'email': email});
    _requireStatus('resendRegistration', response, 202);
  }

  Future<void> requestPasswordReset(String email) async {
    final response = await _post('/api/auth/password-reset', {'email': email});
    _requireStatus('requestPasswordReset', response, 202);
  }

  Future<AuthToken> confirmPasswordReset(String email, String code, String newPassword) async {
    final response = await _post('/api/auth/password-reset/confirm', {
      'email': email,
      'code': code,
      'newPassword': newPassword,
    });
    return _readToken('confirmPasswordReset', response, 200);
  }

  Future<void> requestPasswordChangeCode({
    required String token,
    required String currentPassword,
    required String newPassword,
  }) async {
    final response = await _post('/api/me/password/code', {
      'currentPassword': currentPassword,
      'newPassword': newPassword,
    }, token: token);
    _requireStatus('requestPasswordChangeCode', response, 202);
  }

  Future<AuthToken> confirmPasswordChange({required String token, required String code}) {
    return _request('confirmPasswordChange', 200, (headers) {
      return http.put(
        _url('/api/me/password'),
        headers: {...headers, 'Authorization': 'Bearer $token'},
        body: jsonEncode({'code': code}),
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
    return _readToken(operation, response, expectedStatus);
  }

  Future<http.Response> _post(String path, Map<String, String> body, {String? token}) {
    return http
        .post(
          _url(path),
          headers: {
            'Content-Type': 'application/json',
            if (token != null) 'Authorization': 'Bearer $token',
          },
          body: jsonEncode(body),
        )
        .timeout(_timeout);
  }

  void _requireStatus(String operation, http.Response response, int expectedStatus) {
    if (response.statusCode != expectedStatus) {
      throw ApiException.fromResponse(operation, response);
    }
  }

  AuthToken _readToken(String operation, http.Response response, int expectedStatus) {
    _requireStatus(operation, response, expectedStatus);
    final body = jsonDecode(response.body) as Map<String, dynamic>;
    return AuthToken(
      value: body['token'] as String,
      expiresAt: DateTime.parse(body['expiresAt'] as String),
    );
  }

  Uri _url(String path) => Uri.parse('${ApiService.baseUrl}$path');
}
