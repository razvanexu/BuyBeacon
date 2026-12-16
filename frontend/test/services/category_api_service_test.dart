import 'dart:convert';

import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  final requests = <http.Request>[];

  Future<T> answering<T>(String body, Future<T> Function() call, {int status = 200}) {
    requests.clear();
    return http.runWithClient(
      call,
      () => MockClient((request) async {
        requests.add(request);
        return http.Response.bytes(
          utf8.encode(body),
          status,
          headers: {'content-type': 'application/json'},
        );
      }),
    );
  }

  test('suggestions keep the diacritics', () async {
    final result = await answering(
      '[{"id":"fb-2-1-3","name":"Pâine și chifle","parentName":"Brutărie"}]',
      () => ApiService().searchCategories('pâine & unt'),
    );

    expect(requests.single.url.path, '/api/taxonomy/search');
    expect(requests.single.url.queryParameters, {'q': 'pâine & unt'});
    expect(result.single.name, 'Pâine și chifle');
    expect(result.single.parentName, 'Brutărie');
  });

  test('main categories have no parent', () async {
    final result = await answering(
      '[{"id":"fb","name":"Alimentar","parentName":null}]',
      () => ApiService().getMainCategories(),
    );

    expect(requests.single.url.path, '/api/taxonomy/main-categories');
    expect(result.single.parentName, isNull);
  });

  test('a generic category counts as not chosen', () async {
    final generic = await answering(
      '{"known":true,"category":"store","categoryId":null,"categoryName":null,"shopGroup":null}',
      () => ApiService().getProductCategory('caiet'),
    );
    final exact = await answering(
      '{"known":true,"category":"supermarket","categoryId":"fb-1-3","shopGroup":"fb-1-3"}',
      () => ApiService().getProductCategory('cafea'),
    );

    expect(generic.isChosen, isFalse);
    expect(exact, const ProductCategory(id: 'fb-1-3', shopGroup: 'fb-1-3'));
  });

  test('saving sends the exact category', () async {
    await answering('', () => ApiService().saveProductCategory('cafea', 'fb-1-3'));

    expect(jsonDecode(requests.single.body), {'product': 'cafea', 'categoryId': 'fb-1-3'});
  });

  test('a refused search is reported', () async {
    await expectLater(
      answering('{"code":"X"}', () => ApiService().searchCategories('a'), status: 500),
      throwsA(isA<ApiException>()),
    );
  });
}
