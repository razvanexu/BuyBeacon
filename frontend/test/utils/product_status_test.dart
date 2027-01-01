import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/utils/product_status.dart';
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

  (String, String?)? shown(Product product, List<ShopLocation> shops, LatLng? position) {
    final status = productStatus(product, shops, position);
    return status == null ? null : (status.label.text, status.place);
  }

  final milk = Product(name: 'lapte');

  test('the closest shop with stock is shown', () {
    final shops = [
      shop('Vândut', {'lapte': soldHere}, latitude: 44.4501),
      shop('Vechi', {'lapte': oldStock}, latitude: 44.4502),
      shop('Departe', {'lapte': inStock}, latitude: 44.46),
      shop('Colț', {'lapte': inStock}),
      shop('Categorie', {'lapte': null}, latitude: 44.45),
    ];

    expect(shown(milk, shops, here), ('În stoc', 'Colț · 200 m'));
    expect(shown(milk, shops.take(2).toList(), here), ('Stoc vechi', 'Vechi · 20 m'));
    expect(shown(milk, shops.take(1).toList(), here), ('Vândut aici', 'Vândut · 10 m'));
    expect(shown(milk, [shops.last], here), ('Posibil', 'Categorie · 0 m'));
    expect(shown(milk, shops, null), ('În stoc', 'Departe'));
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
      expect(shown(chosenMilk, [other, chosen], here), text == null ? null : (text, null));
    }
    expect(shown(chosenMilk, [other], here), isNull);
  });

  test('a product just moved does not show the stock of the old place', () {
    const penny = TargetShop(shopId: 'osm:node:Penny', name: 'Penny', latitude: 1, longitude: 1);
    final before = shop('Colț', {'lapte': inStock}, target: ['lapte']);
    final chain = shop('Lidl', {'lapte': inStock}, chain: ['lapte']);

    expect(shown(Product(name: 'lapte', targetShop: penny), [before], here), isNull);
    expect(shown(milk, [before, chain], here), isNull);
    expect(
      shown(
        Product(
          name: 'lapte',
          targetChain: const StoreChain(id: 'profi', name: 'Profi'),
        ),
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

    expect(shown(chainMilk, [other, emptyLidl, lidl], here), ('În stoc', 'Lidl Titan · 200 m'));
    expect(shown(chainMilk, [other, emptyLidl], here), isNull);
  });

  test('the closest possible shop is shown while no stock is known', () {
    final shops = [
      shop('Departe', {'lapte': null}, latitude: 44.46),
      shop('Fără lapte', {'lapte': notSold}, latitude: 44.4501),
      shop('Aproape', {'lapte': null}),
    ];

    expect(shown(milk, shops, here), ('Posibil', 'Aproape · 200 m'));
    expect(shown(milk, [shops[1]], here), isNull);
    expect(shown(milk, [], here), isNull);
  });
}
