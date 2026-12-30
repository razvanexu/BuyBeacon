import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/utils/current_stock.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  const inStock = StockState.inStock;
  const soldHere = StockState.soldHere;
  const here = LatLng(44.45, 26.07);
  final milk = Product(name: 'lapte');
  final bread = Product(name: 'paine');

  ShopLocation shop(
    String id,
    Map<String, StockState?> stock, {
    String? storeId,
    String source = 'openstreetmap',
    double latitude = 44.451,
    List<String> target = const [],
  }) => ShopLocation(
    shopId: id,
    companyStoreId: storeId,
    name: id,
    latitude: latitude,
    longitude: 26.07,
    products: stock.keys.toList(),
    targetProducts: target,
    availability: {for (final MapEntry(:key, :value) in stock.entries) key: ?value},
    source: source,
  );

  ShopLocation answer(
    String id,
    Map<String, StockState> stock, {
    String storeId = 'store:7',
    double latitude = 44.451,
  }) => shop(id, stock, storeId: storeId, source: 'company', latitude: latitude);

  StockAnswer stockOf(List<ShopLocation> shops, {Set<String> asked = const {'lapte', 'paine'}}) =>
      StockAnswer(products: asked, shops: shops);

  test('the state of each product is replaced', () {
    final before = shop('osm:node:1', {'lapte': inStock, 'paine': null});

    final after = withCurrentStock(
      [before],
      [milk, bread],
      stockOf([
        answer('osm:node:1', {'lapte': soldHere}),
      ]),
      here,
    );

    expect(after.single.availability, {'lapte': soldHere});
    expect(after.single.products, ['lapte', 'paine']);
    expect(after.single.source, 'openstreetmap');
  });

  test('a map shop loses the product its company took off the list', () {
    final after = withCurrentStock(
      [
        shop('osm:node:1', {'lapte': inStock, 'paine': soldHere}),
        shop('osm:node:2', {'lapte': inStock}),
      ],
      [milk, bread],
      stockOf([
        answer('osm:node:1', {'paine': soldHere}),
      ]),
      here,
    );

    expect(after.single.shopId, 'osm:node:1');
    expect(after.single.products, ['paine']);
  });

  test('a shop that just got the product appears, one that no longer sells it goes away', () {
    final before = [
      shop('store:8', {'lapte': inStock}, storeId: 'store:8', source: 'company'),
      shop('osm:node:2', {'lapte': null}),
    ];

    final after = withCurrentStock(
      before,
      [milk, bread],
      stockOf([
        answer('osm:node:1', {'paine': inStock}),
      ]),
      here,
    );

    expect(after.map((shop) => shop.shopId), ['osm:node:2', 'osm:node:1']);
    expect(after.first.availability, isEmpty);
    expect(after.last.availability, {'paine': inStock});
  });

  test('a map shop gets the products found only in the list of its company', () {
    final after = withCurrentStock(
      [
        shop('osm:node:1', {'lapte': null}),
      ],
      [milk, bread],
      stockOf([
        answer('osm:node:1', {'paine': inStock}),
      ]),
      here,
    );

    expect(after.single.products, ['lapte', 'paine']);
    expect(after.single.availability, {'paine': inStock});
  });

  test('products that were not asked keep what is known about them', () {
    final after = withCurrentStock(
      [
        shop('store:8', {'lapte': inStock, 'paine': soldHere}, source: 'company'),
      ],
      [milk, bread],
      stockOf([], asked: {'lapte'}),
      here,
    );

    expect(after.single.products, ['paine']);
    expect(after.single.availability, {'paine': soldHere});
  });

  test('a chosen shop shows its state at any distance, but not the products put elsewhere', () {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 45, longitude: 26.07);
    final products = [Product(name: 'unt', targetShop: corner), milk];
    final chosen = shop('store:7', {'unt': null}, latitude: 45, target: ['unt']);

    final after = withCurrentStock(
      [chosen],
      products,
      stockOf([
        answer('osm:node:1', {'unt': inStock, 'lapte': inStock}, latitude: 45),
      ], asked: {'unt', 'lapte'}),
      here,
    );

    expect(after.single.shopId, 'store:7');
    expect(after.single.products, ['unt']);
    expect(after.single.availability, {'unt': inStock});
  });

  for (final newId in ['osm:node:2', 'store:7']) {
    test('the stock of a store that left the map point is shown only at $newId', () {
      final after = withCurrentStock(
        [
          shop('osm:node:1', {'lapte': inStock}, storeId: 'store:7'),
        ],
        [milk],
        stockOf([
          answer(newId, {'lapte': inStock}, latitude: 44.455),
        ]),
        here,
      );

      expect(after.single.shopId, newId);
      expect(after.single.latitude, 44.455);
      expect(after.single.availability, {'lapte': inStock});
    });
  }

  test('a chosen store keeps one pin, at the address saved with the product', () {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.451, longitude: 26.07);
    final before = shop(
      'osm:node:1',
      {'unt': null, 'lapte': inStock},
      storeId: 'store:7',
      target: ['unt'],
    ).copyWith(shopId: 'store:7');

    final after = withCurrentStock(
      [before],
      [Product(name: 'unt', targetShop: corner), milk],
      stockOf([
        answer('store:7', {'unt': inStock, 'lapte': soldHere}, latitude: 44.455),
      ], asked: {'unt', 'lapte'}),
      here,
    );

    expect((after.single.shopId, after.single.latitude), ('store:7', 44.451));
    expect(after.single.availability, {'unt': inStock, 'lapte': soldHere});
  });

  test('a store that is not on the map moves its pin to the new address', () {
    final after = withCurrentStock(
      [
        shop('store:7', {'lapte': inStock}, storeId: 'store:7', source: 'company'),
      ],
      [milk],
      stockOf([
        answer('store:7', {'lapte': soldHere}, latitude: 44.455),
      ]),
      here,
    );

    expect((after.single.shopId, after.single.latitude), ('store:7', 44.455));
    expect(after.single.availability, {'lapte': soldHere});
  });
}
