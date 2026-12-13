import 'dart:convert';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/auth_api_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  const success = '{"token":"jwt","expiresAt":"2026-12-20T10:00:00Z"}';
  final service = AuthApiService();
  late http.Request sent;

  Future<T> withResponse<T>(int status, String body, Future<T> Function() call) {
    return http.runWithClient(
      call,
      () => MockClient((request) async {
        sent = request;
        return http.Response(body, status);
      }),
    );
  }

  test('register sends the credentials and reads the token', () async {
    final token = await withResponse(
      201,
      success,
      () => service.register('ana@example.com', 'parola-buna'),
    );

    expect(sent.method, 'POST');
    expect(sent.url.path, '/api/auth/register');
    expect(jsonDecode(sent.body), {'email': 'ana@example.com', 'password': 'parola-buna'});
    expect(sent.headers.containsKey('Authorization'), isFalse);
    expect(token.value, 'jwt');
    expect(token.expiresAt, DateTime.utc(2026, 12, 20, 10));
  });

  test('login uses its own path', () async {
    await withResponse(200, success, () => service.login('ana@example.com', 'parola-buna'));

    expect(sent.url.path, '/api/auth/login');
  });

  test('changePassword sends the token', () async {
    await withResponse(
      200,
      success,
      () => service.changePassword(token: 'old', currentPassword: 'a', newPassword: 'b'),
    );

    expect(sent.method, 'PUT');
    expect(sent.url.path, '/api/me/password');
    expect(sent.headers['Authorization'], 'Bearer old');
    expect(jsonDecode(sent.body), {'currentPassword': 'a', 'newPassword': 'b'});
  });

  test('an error keeps the status and the code of the backend', () async {
    await expectLater(
      withResponse(
        409,
        '{"error":"x","code":"EMAIL_ALREADY_USED","status":"409"}',
        () => service.register('ana@example.com', 'parola-buna'),
      ),
      throwsA(
        isA<ApiException>()
            .having((e) => e.statusCode, 'statusCode', 409)
            .having((e) => e.code, 'code', 'EMAIL_ALREADY_USED'),
      ),
    );
  });

  test('an error page without json has no code', () async {
    for (final body in ['<html>502</html>', '', '[]', '{"code":5}']) {
      await expectLater(
        withResponse(502, body, () => service.login('a', 'b')),
        throwsA(
          isA<ApiException>()
              .having((e) => e.statusCode, 'statusCode', 502)
              .having((e) => e.code, 'code', isNull),
        ),
      );
    }
  });

  test('a shop search sends the token only when there is one', () async {
    final products = [Product(name: 'paine')];

    await withResponse(200, '[]', () => ApiService().findShops(products, token: 'jwt'));
    expect(sent.headers['Authorization'], 'Bearer jwt');

    await withResponse(200, '[]', () => ApiService().findShops(products));
    expect(sent.headers.containsKey('Authorization'), isFalse);
  });
}
