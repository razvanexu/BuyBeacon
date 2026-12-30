import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/stock_texts.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  const inStock = StockState.inStock;
  const oldStock = StockState.oldStock;
  const soldHere = StockState.soldHere;
  const notSold = StockState.notSold;
  const here = LatLng(44.45, 26.07);

  ShopLocation shop(
    String name,
    Map<String, StockState?> stock, {
    double latitude = 44.4518,
    List<String> target = const [],
    List<String> chain = const [],
    String chainId = 'lidl',
  }) => ShopLocation(
    shopId: 'osm:node:$name',
    name: name,
    latitude: latitude,
    longitude: 26.07,
    products: stock.keys.toList(),
    targetProducts: target,
    chainProducts: chain,
    chainId: chain.isEmpty ? null : chainId,
    availability: {for (final MapEntry(:key, :value) in stock.entries) key: ?value},
  );

  group('in the list', () {
    final milk = Product(name: 'lapte');

    test('the closest shop with stock is shown', () {
      final shops = [
        shop('Vândut', {'lapte': soldHere}, latitude: 44.4501),
        shop('Vechi', {'lapte': oldStock}, latitude: 44.4502),
        shop('Departe', {'lapte': inStock}, latitude: 44.46),
        shop('Colț', {'lapte': inStock}),
        shop('Categorie', {'lapte': null}, latitude: 44.45),
      ];

      expect(stockInList(milk, shops, here), 'În stoc la Colț · 200 m');
      expect(stockInList(milk, shops.take(2).toList(), here), 'Stoc vechi la Vechi · 20 m');
      expect(stockInList(milk, shops.take(1).toList(), here), 'Se vinde la Vândut · 10 m');
      expect(stockInList(milk, [shops.last], here), isNull);
      expect(stockInList(milk, shops, null), 'În stoc la Departe');
    });

    test('a product put at a shop shows only the state there', () {
      const corner = TargetShop(shopId: 'osm:node:Colț', name: 'Colț', latitude: 1, longitude: 1);
      final chosenMilk = Product(name: 'lapte', targetShop: corner);
      final other = shop('Altul', {'lapte': inStock});

      for (final (state, text) in [
        (inStock, 'În stoc'),
        (oldStock, 'Stoc vechi'),
        (soldHere, 'Vândut aici'),
        (notSold, 'Nu se vinde aici'),
        (null, null),
      ]) {
        final chosen = shop('Colț', {'lapte': state}, target: ['lapte']);
        expect(stockInList(chosenMilk, [other, chosen], here), text);
      }
      expect(stockInList(chosenMilk, [other], here), isNull);
    });

    test('a product just moved does not show the stock of the old place', () {
      const penny = TargetShop(shopId: 'osm:node:Penny', name: 'Penny', latitude: 1, longitude: 1);
      final before = shop('Colț', {'lapte': inStock}, target: ['lapte']);
      final chain = shop('Lidl', {'lapte': inStock}, chain: ['lapte']);

      expect(stockInList(Product(name: 'lapte', targetShop: penny), [before], here), isNull);
      expect(stockInList(milk, [before, chain], here), isNull);
      expect(
        stockInList(
          Product(name: 'lapte', targetChain: const StoreChain(id: 'profi', name: 'Profi')),
          [before, chain],
          here,
        ),
        isNull,
      );
    });

    test('a product put at a chain shows only the shops of the chain', () {
      final chainMilk = Product(
        name: 'lapte',
        targetChain: const StoreChain(id: 'lidl', name: 'Lidl'),
      );
      final other = shop('Altul', {'lapte': inStock}, latitude: 44.4501);
      final lidl = shop('Lidl Titan', {'lapte': inStock}, chain: ['lapte']);
      final emptyLidl = shop('Lidl Nord', {'lapte': notSold}, chain: ['lapte'], latitude: 44.4501);

      expect(stockInList(chainMilk, [other, emptyLidl, lidl], here), 'În stoc la Lidl Titan · 200 m');
      expect(stockInList(chainMilk, [other, emptyLidl], here), isNull);
    });
  });

  group('at a shop', () {
    test('one product is a short sentence', () {
      for (final (state, text) in [
        (inStock, 'Lapte în stoc'),
        (oldStock, 'Lapte, stoc vechi'),
        (soldHere, 'Lapte vândut aici'),
        (notSold, 'Lapte nu se vinde aici'),
        (null, 'Posibil: lapte'),
      ]) {
        final corner = shop('Colț', {'lapte': state});
        expect(stockAtShop(corner, corner.products), text);
      }
      final phones = shop('Colț', {'iPhone 15': inStock});
      expect(stockAtShop(phones, phones.products), 'iPhone 15 în stoc');
    });

    test('several products are grouped, with the stock first', () {
      final corner = shop('Colț', {
        'mere': null,
        'paine': soldHere,
        'lapte': inStock,
        'cuie': notSold,
        'unt': oldStock,
        'oua': inStock,
      });

      expect(
        stockAtShop(corner, corner.products),
        'În stoc: lapte, oua. Stoc vechi: unt. Vândute aici: paine. Posibil: mere. '
        'Nu se vând aici: cuie',
      );
      expect(stockAtShop(corner, ['lapte', 'oua']), 'În stoc: lapte, oua');
    });
  });

  test('distances are short', () {
    expect(shortDistance(3), '0 m');
    expect(shortDistance(204), '200 m');
    expect(shortDistance(994), '990 m');
    expect(shortDistance(996), '1,0 km');
    expect(shortDistance(1240), '1,2 km');
  });
}
