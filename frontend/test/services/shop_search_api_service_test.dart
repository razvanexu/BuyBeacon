import 'dart:convert';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  const lidl = StoreChain(id: 'lidl', name: 'Lidl');
  late Map<String, dynamic> sent;

  Future<List<ShopLocation>> search(List<Product> products) {
    return http.runWithClient(
      () => ApiService().findShops(products, token: 'abc'),
      () => MockClient((request) async {
        sent = jsonDecode(request.body) as Map<String, dynamic>;
        return http.Response(
          '[{"storeName":"Lidl","latitude":44.4,"longitude":26.1,"products":[],'
          '"source":"openstreetmap","matchConfidence":"CHAIN_MATCH","chainId":"lidl"}]',
          200,
        );
      }),
    );
  }

  test('products with a chain are sent as one chain, not as products', () async {
    final shops = await search([
      Product(name: 'cafea'),
      Product(name: 'unt', targetChain: lidl),
      Product(name: 'cheddar', targetChain: lidl),
    ]);

    expect(sent, {
      'products': ['cafea'],
      'chains': ['lidl'],
    });
    expect(shops.single.chainId, 'lidl');
    expect(shops.single.evidenceLabel, 'Magazin din lanțul ales');
  });

  test('a search without chains is sent as before', () async {
    await search([Product(name: 'cafea')]);

    expect(sent, {
      'products': ['cafea'],
    });
  });
}
