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
    expect(token?.value, 'jwt');
    expect(token?.expiresAt, DateTime.utc(2026, 12, 20, 10));
  });

  test('202 registration has no token and needs confirmation', () async {
    expect(
      await withResponse(202, '', () => service.register('ana@example.com', 'password')),
      isNull,
    );
  });

  test('reads the email option and supports servers without it', () async {
    expect(
      await withResponse(200, '{"accountEmailsEnabled":true}', service.accountEmailsEnabled),
      isTrue,
    );
    expect(sent.method, 'GET');
    expect(sent.url.path, '/api/auth/options');
    expect(
      await withResponse(200, '{"accountEmailsEnabled":false}', service.accountEmailsEnabled),
      isFalse,
    );
    expect(await withResponse(404, '', service.accountEmailsEnabled), isFalse);
  });

  test('confirmation and registration resend use the expected paths', () async {
    final token = await withResponse(
      201,
      success,
      () => service.confirmRegistration('ana@example.com', '012345'),
    );
    expect(sent.url.path, '/api/auth/register/confirm');
    expect(jsonDecode(sent.body), {'email': 'ana@example.com', 'code': '012345'});
    expect(token.value, 'jwt');

    await withResponse(202, '', () => service.resendRegistration('ana@example.com'));
    expect(sent.url.path, '/api/auth/register/resend');
    expect(jsonDecode(sent.body), {'email': 'ana@example.com'});
  });

  test('password reset requests a code then sends the new password', () async {
    await withResponse(202, '', () => service.requestPasswordReset('ana@example.com'));
    expect(sent.url.path, '/api/auth/password-reset');
    expect(jsonDecode(sent.body), {'email': 'ana@example.com'});
    expect(sent.headers.containsKey('Authorization'), isFalse);

    final token = await withResponse(
      200,
      success,
      () => service.confirmPasswordReset('ana@example.com', '123456', 'new-password'),
    );
    expect(sent.url.path, '/api/auth/password-reset/confirm');
    expect(jsonDecode(sent.body), {
      'email': 'ana@example.com',
      'code': '123456',
      'newPassword': 'new-password',
    });
    expect(token.value, 'jwt');
  });

  test('password change code and confirmation use the current token', () async {
    await withResponse(
      202,
      '',
      () => service.requestPasswordChangeCode(token: 'old', currentPassword: 'a', newPassword: 'b'),
    );
    expect(sent.url.path, '/api/me/password/code');
    expect(sent.headers['Authorization'], 'Bearer old');
    expect(jsonDecode(sent.body), {'currentPassword': 'a', 'newPassword': 'b'});

    await withResponse(
      200,
      success,
      () => service.confirmPasswordChange(token: 'old', code: '123456'),
    );
    expect(sent.method, 'PUT');
    expect(sent.url.path, '/api/me/password');
    expect(sent.headers['Authorization'], 'Bearer old');
    expect(jsonDecode(sent.body), {'code': '123456'});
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
