import 'dart:async';
import 'dart:io';

import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

void main() {
  test('each account error has its own message', () {
    const codes = [
      'CREDENTIALS_REQUIRED',
      'INVALID_EMAIL',
      'PASSWORD_TOO_SHORT',
      'PASSWORD_TOO_LONG',
      'PASSWORD_UNCHANGED',
      'WRONG_CURRENT_PASSWORD',
      'INVALID_CREDENTIALS',
      'ACCOUNT_DISABLED',
      'EMAIL_ALREADY_USED',
      'EMAIL_NOT_CONFIRMED',
      'EMAIL_UNAVAILABLE',
      'INVALID_CODE',
      'CODE_EXPIRED',
      'FEATURE_DISABLED',
      'TOO_MANY_ATTEMPTS',
      'LOGIN_REQUIRED',
      'PRODUCT_ALREADY_IN_LIST',
      'PRODUCT_NOT_FOUND',
      'PRODUCT_NAME_REQUIRED',
      'PRODUCT_NAME_TOO_LONG',
      'PRODUCT_LIMIT_EXCEEDED',
      'SOMETHING_NEW',
    ];

    final messages = codes.map((code) => errorMessage(ApiException('x', code: code))).toSet();

    expect(messages, hasLength(codes.length));
  });

  test('unknown errors get a general message', () {
    final general = errorMessage(Exception('x'));

    expect(errorMessage(ApiException('x', statusCode: 502)), general);
    expect(errorMessage(ApiException('x', code: 'SOMETHING_NEW')), general);
    expect(general, isNot(contains('Exception')));
  });

  test('the guest limit names the number of products', () {
    expect(errorMessage(const GuestLimitException(1)), contains('cel mult un produs.'));
    expect(errorMessage(const GuestLimitException(3)), contains('cel mult 3 produse.'));
    expect(errorMessage(const GuestLimitException(50)), contains('cel mult 50 de produse.'));
    expect(errorMessage(const GuestLimitException(103)), contains('cel mult 103 produse.'));
  });

  test('network problems are named', () {
    expect(errorMessage(const SocketException('x')), contains('internetul'));
    expect(errorMessage(http.ClientException('x')), contains('internetul'));
    expect(errorMessage(TimeoutException('x')), contains('nu răspunde'));
  });
}
