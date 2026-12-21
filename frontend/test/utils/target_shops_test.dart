import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/utils/target_shops.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const mega = TargetShop(
    shopId: 'osm:node:1',
    name: 'Mega Image',
    latitude: 44.5,
    longitude: 26.2,
  );

  ShopLocation shop(String? id, double latitude, List<String> products) => ShopLocation(
    shopId: id,
    name: 'shop $id',
    latitude: latitude,
    longitude: 26.2,
    products: products,
  );

  test('without a chosen shop nothing changes', () {
    final shops = [
      shop('osm:node:9', 44.4, ['lapte']),
    ];

    expect(withTargetShops(shops, [Product(name: 'lapte')]), same(shops));
  });

  test('the chosen shop is added once for all its products', () {
    final result = withTargetShops(const [], [
      Product(name: 'lapte', targetShop: mega),
      Product(name: 'paine', targetShop: mega),
    ]);

    expect(result.single.name, 'Mega Image');
    expect(result.single.products, ['lapte', 'paine']);
    expect(result.single.targetProducts, ['lapte', 'paine']);
    expect(result.single.isOpenStreetMap, isTrue);
  });

  test('a chosen Google Places shop keeps its source', () {
    const penny = TargetShop(shopId: 'place:x', name: 'Penny', latitude: 44.5, longitude: 26.2);

    final result = withTargetShops(const [], [Product(name: 'lapte', targetShop: penny)]);

    expect(result.single.isOpenStreetMap, isFalse);
  });

  test('a found shop that is also the chosen one is not doubled', () {
    for (final found in [
      shop('osm:node:1', 44.49, ['cafea']),
      shop(null, 44.5, ['cafea']),
    ]) {
      final result = withTargetShops(
        [found],
        [Product(name: 'cafea'), Product(name: 'lapte', targetShop: mega)],
      );

      expect(result.single.products, ['cafea', 'lapte']);
      expect(result.single.targetProducts, ['lapte']);
    }
  });

  test('other shops lose the product and disappear if it was their only one', () {
    final result = withTargetShops(
      [
        shop('osm:node:8', 44.41, ['lapte']),
        shop('osm:node:9', 44.42, ['lapte', 'cafea']),
      ],
      [Product(name: 'lapte', targetShop: mega), Product(name: 'cafea')],
    );

    expect(result.map((shop) => shop.shopId), ['osm:node:9', 'osm:node:1']);
    expect(result.first.products, ['cafea']);
  });

  test('distinct targets at the same coordinates stay separate', () {
    const other = TargetShop(shopId: 'place:x', name: 'Other', latitude: 44.5, longitude: 26.2);
    final result = withTargetShops(
      [
        shop(null, 44.5, ['cafea']),
      ],
      [
        Product(name: 'cafea'),
        Product(name: 'lapte', targetShop: mega),
        Product(name: 'paine', targetShop: other),
      ],
    );
    expect(result.map((s) => s.shopId), [mega.shopId, other.shopId]);
    expect(result.first.products, ['cafea', 'lapte']);
    expect(result.last.products, ['paine']);
  });

  group('chains', () {
    const lidl = StoreChain(id: 'lidl', name: 'Lidl');
    final cheddar = Product(name: 'cheddar', targetChain: lidl);
    final butter = Product(name: 'unt', targetChain: lidl);

    ShopLocation lidlShop(String id, List<String> products) => ShopLocation(
      shopId: id,
      name: 'Lidl',
      latitude: 44.45,
      longitude: 26.2,
      products: products,
      chainId: 'lidl',
    );

    test('every shop of the chain gets the products assigned to it', () {
      final result = withTargetShops(
        [
          lidlShop('a', []),
          lidlShop('b', ['cafea']),
          shop('osm:node:9', 44.4, ['cheddar']),
        ],
        [cheddar, butter, Product(name: 'cafea')],
      );

      expect(result.map((shop) => shop.shopId), ['a', 'b']);
      expect(result.first.products, ['cheddar', 'unt']);
      expect(result.last.products, ['cafea', 'cheddar', 'unt']);
      expect(result.last.chainProducts, ['cheddar', 'unt']);
      expect(result.last.targetProducts, isEmpty);
    });

    test('applying the same list again changes nothing', () {
      final once = withTargetShops([lidlShop('a', [])], [cheddar]);
      final twice = withTargetShops(once, [cheddar]);

      expect(twice.single.products, ['cheddar']);
      expect(twice.single.chainProducts, ['cheddar']);
    });

    test('a shop can be chosen for one product and its chain for another', () {
      final result = withTargetShops(
        [lidlShop('osm:node:1', [])],
        [cheddar, Product(name: 'lapte', targetShop: mega)],
      );

      expect(result.single.products, ['cheddar', 'lapte']);
      expect(result.single.chainProducts, ['cheddar']);
      expect(result.single.targetProducts, ['lapte']);
    });
  });

  test('changing the chosen shop leaves the old one', () {
    const froo = TargetShop(shopId: 'osm:way:2', name: 'Froo', latitude: 44.6, longitude: 26.2);
    final before = withTargetShops(const [], [Product(name: 'lapte', targetShop: mega)]);

    final after = withTargetShops(before, [Product(name: 'lapte', targetShop: froo)]);

    expect(after.single.name, 'Froo');
  });
}
