import 'dart:convert';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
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
    expect(shops.single.matchConfidence, 'CHAIN_MATCH');
  });

  test('a stock request sends every product and each chosen shop once', () async {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.4, longitude: 26.1);
    late http.Request request;

    final StockAnswer stock = await http.runWithClient(
      () => ApiService().findStock(
        [
          Product(name: 'lapte 1L', targetShop: corner),
          Product(name: 'unt', targetShop: corner),
          Product(name: 'cheddar', targetChain: lidl),
        ],
        latitude: 44.45,
        longitude: 26.07,
        token: 'abc',
      ),
      () => MockClient((sentRequest) async {
        request = sentRequest;
        return http.Response.bytes(
          utf8.encode(
            '[{"shopId":"osm:node:1","companyStoreId":"store:7","storeName":"Colț",'
            '"latitude":44.4,"longitude":26.1,"products":["lapte 1L"],"source":"company",'
            '"availability":{"lapte 1L":"IN_STOCK"}}]',
          ),
          200,
          headers: {'content-type': 'application/json'},
        );
      }),
    );

    expect(request.url.path, '/api/shops/stock');
    expect(request.headers['Authorization'], 'Bearer abc');
    expect(jsonDecode(request.body), {
      'products': ['lapte 1L', 'unt', 'cheddar'],
      'shopIds': ['store:7'],
      'latitude': 44.45,
      'longitude': 26.07,
    });
    expect(stock.products, {'lapte 1L', 'unt', 'cheddar'});
    expect(stock.shops.single.name, 'Colț');
    expect(stock.shops.single.availability, {'lapte 1L': StockState.inStock});
  });

  test('a search without chains is sent as before', () async {
    await search([Product(name: 'cafea')]);

    expect(sent, {
      'products': ['cafea'],
    });
  });
}
