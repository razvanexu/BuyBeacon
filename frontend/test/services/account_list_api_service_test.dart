import 'dart:convert';

import 'package:buy_beacon/services/account_list_api_service.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  final service = AccountListApiService();
  late http.Request sent;

  Future<T> answering<T>(int status, String body, Future<T> Function() call) {
    return http.runWithClient(
      call,
      () => MockClient((request) async {
        sent = request;
        return http.Response.bytes(utf8.encode(body), status);
      }),
    );
  }

  test('reads the list with the account token', () async {
    final products = await answering(
      200,
      '[{"id":7,"name":"pâine","resolved":false}]',
      () => service.getProducts('abc'),
    );

    expect(products.single.id, 7);
    expect(products.single.name, 'pâine');
    expect(sent.method, 'GET');
    expect(sent.url.path, '/api/me/list');
    expect(sent.headers['Authorization'], 'Bearer abc');
  });

  test('adds a product and returns the one saved on the server', () async {
    final product = await answering(
      201,
      '{"id":8,"name":"lapte","resolved":false}',
      () => service.addProduct('abc', 'lapte'),
    );

    expect(product.id, 8);
    expect(jsonDecode(sent.body), {'name': 'lapte'});
  });

  test('chooses a shop for a product', () async {
    final product = await answering(
      200,
      '{"id":8,"name":"lapte","targetShop":'
      '{"shopId":"osm:node:1","name":"Băcănia","latitude":44,"longitude":26.1}}',
      () => service.setTargetShop('abc', 8, 'osm:node:1'),
    );

    expect((sent.method, sent.url.path), ('PUT', '/api/me/list/8/target-shop'));
    expect(jsonDecode(sent.body), {'shopId': 'osm:node:1'});
    expect(product.targetShop?.name, 'Băcănia');
    expect(product.targetShop?.latitude, 44.0);
  });

  test('accepts any shop again', () async {
    final product = await answering(
      200,
      '{"id":8,"name":"lapte","targetShop":null}',
      () => service.setTargetShop('abc', 8, null),
    );

    expect((sent.method, sent.url.path), ('DELETE', '/api/me/list/8/target-shop'));
    expect(product.targetShop, isNull);
  });

  test('chooses and removes a chain for a product', () async {
    final product = await answering(
      200,
      '{"id":8,"name":"lapte","targetShop":null,"targetChain":{"id":"lidl","name":"Lidl"}}',
      () => service.setTargetChain('abc', 8, 'lidl'),
    );

    expect((sent.method, sent.url.path), ('PUT', '/api/me/list/8/target-chain'));
    expect(jsonDecode(sent.body), {'chainId': 'lidl'});
    expect(product.targetChain?.name, 'Lidl');

    final cleared = await answering(
      200,
      '{"id":8,"name":"lapte","targetShop":null,"targetChain":null}',
      () => service.setTargetChain('abc', 8, null),
    );

    expect((sent.method, sent.url.path), ('DELETE', '/api/me/list/8/target-chain'));
    expect(cleared.targetChain, isNull);
  });

  test('reads the chains with the account token', () async {
    final chains = await answering(
      200,
      '[{"id":"la-doi-pasi","name":"La Doi Pași"}]',
      () => service.getChains('abc'),
    );

    expect(chains.single.name, 'La Doi Pași');
    expect(sent.url.path, '/api/chains');
    expect(sent.headers['Authorization'], 'Bearer abc');
  });

  test('deletes a product by id', () async {
    await answering(204, '', () => service.deleteProduct('abc', 8));

    expect(sent.method, 'DELETE');
    expect(sent.url.path, '/api/me/list/8');
  });

  test('keeps the status and code of a refused request', () async {
    await expectLater(
      answering(
        409,
        '{"error":"x","code":"PRODUCT_ALREADY_IN_LIST","status":409}',
        () => service.addProduct('abc', 'lapte'),
      ),
      throwsA(
        isA<ApiException>()
            .having((e) => e.statusCode, 'statusCode', 409)
            .having((e) => e.code, 'code', ApiException.productAlreadyInList),
      ),
    );
  });
}
