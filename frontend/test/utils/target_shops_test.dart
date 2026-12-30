import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/stock_state.dart';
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

  test('a chosen company store that is not on the map has the company as source', () {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.5, longitude: 26.2);

    final result = withTargetShops(const [], [Product(name: 'lapte', targetShop: corner)]);

    expect(result.single.isCompany, isTrue);
  });

  test('a company store chosen before it was linked to the map has one pin', () {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.5, longitude: 26.2);
    final onMap = ShopLocation(
      shopId: 'osm:node:1',
      companyStoreId: 'store:7',
      name: 'Colț',
      latitude: 44.5,
      longitude: 26.2,
      products: ['cafea'],
      source: 'openstreetmap',
    );

    final result = withTargetShops(
      [onMap],
      [Product(name: 'cafea'), Product(name: 'lapte', targetShop: corner)],
    );

    expect(result.single.shopId, 'store:7');
    expect(result.single.products, ['cafea', 'lapte']);
    expect(result.single.targetProducts, ['lapte']);
  });

  test('products put at the same store under its old and new id stay together', () {
    const byStore = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.5, longitude: 26.2);
    final onMap = ShopLocation(
      shopId: 'osm:node:1',
      companyStoreId: 'store:7',
      name: 'Colț',
      latitude: 44.5,
      longitude: 26.2,
      products: ['cafea'],
    );
    final milk = Product(name: 'lapte', targetShop: mega);
    final butter = Product(name: 'unt', targetShop: byStore);

    for (final products in [
      [milk, butter],
      [butter, milk],
    ]) {
      final result = withTargetShops([onMap], [Product(name: 'cafea'), ...products]);

      expect(result.single.targetProducts, unorderedEquals(['lapte', 'unt']));
      expect(result.single.hasId('osm:node:1'), isTrue);
      expect(result.single.hasId('store:7'), isTrue);
    }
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

  group('the stock of the chosen shops', () {
    ShopLocation answer(String? id, Map<String, StockState> stock, {String? storeId}) =>
        ShopLocation(
          shopId: id,
          companyStoreId: storeId,
          name: 'Colț',
          latitude: 44.5,
          longitude: 26.2,
          products: stock.keys.toList(),
          availability: stock,
        );

    Map<String, StockState> stockOf(List<Product> products, StockAnswer stock) =>
        withChosenStock(
          withTargetShops(const [], products),
          products,
          stock,
        ).single.availability;

    test('says what is in stock and what the shop does not sell', () {
      final stock = StockAnswer(
        products: {'lapte', 'unt'},
        shops: [
          answer('osm:node:1', {'lapte': StockState.inStock}),
        ],
      );

      expect(
        stockOf([
          Product(name: 'lapte', targetShop: mega),
          Product(name: 'unt', targetShop: mega),
          Product(name: 'paine', targetShop: mega),
        ], stock),
        {'lapte': StockState.inStock, 'unt': StockState.notSold},
      );
    });

    test('is unknown for a shop missing from the answer', () {
      final stock = StockAnswer(
        products: {'lapte'},
        shops: [
          answer('osm:node:2', {'lapte': StockState.inStock}),
        ],
      );

      expect(stockOf([Product(name: 'lapte', targetShop: mega)], stock), isEmpty);
    });

    test('is found by the id of the company store', () {
      const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.5, longitude: 26.2);
      final stock = StockAnswer(
        products: {'lapte'},
        shops: [
          answer('osm:node:1', {'lapte': StockState.oldStock}, storeId: 'store:7'),
        ],
      );

      expect(stockOf([Product(name: 'lapte', targetShop: corner)], stock), {
        'lapte': StockState.oldStock,
      });
    });

    test('replaces the old one and leaves the other products alone', () {
      final before = ShopLocation(
        shopId: 'osm:node:1',
        name: 'Colț',
        latitude: 44.5,
        longitude: 26.2,
        products: ['cafea'],
        availability: const {'cafea': StockState.soldHere, 'lapte': StockState.inStock},
      );
      final products = [Product(name: 'cafea'), Product(name: 'lapte', targetShop: mega)];
      final shops = withTargetShops([before], products);

      expect(withChosenStock(shops, products, const StockAnswer()).single.availability, {
        'cafea': StockState.soldHere,
      });
    });

    test('never comes from the new place of a store that left the chosen one', () {
      const byStore = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.5, longitude: 26.2);
      final before = ShopLocation(
        shopId: 'osm:node:1',
        companyStoreId: 'store:7',
        name: 'Colț',
        latitude: 44.5,
        longitude: 26.2,
        products: ['cafea'],
      );
      final moved = StockAnswer(
        products: {'lapte', 'unt'},
        shops: [
          answer('osm:node:2', {
            'lapte': StockState.inStock,
            'unt': StockState.inStock,
          }, storeId: 'store:7'),
        ],
      );
      final products = [
        Product(name: 'cafea'),
        Product(name: 'lapte', targetShop: mega),
        Product(name: 'unt', targetShop: byStore),
      ];

      final shops = withChosenStock(withTargetShops([before], products), products, moved);

      expect(shops.single.availability, {'unt': StockState.inStock});
    });

    final cheddar = Product(
      name: 'cheddar',
      targetChain: const StoreChain(id: 'lidl', name: 'Lidl'),
    );

    test('of a chain does not follow a store that left the map point', () {
      const byStore = TargetShop(shopId: 'store:7', name: 'Lidl', latitude: 44.5, longitude: 26.2);
      final before = ShopLocation(
        shopId: 'osm:node:5',
        companyStoreId: 'store:7',
        name: 'Lidl',
        latitude: 44.5,
        longitude: 26.2,
        products: [],
        chainId: 'lidl',
      );
      final products = [cheddar, Product(name: 'unt', targetShop: byStore)];
      Map<String, StockState> stockFrom(String mapId) => withChosenStock(
        withTargetShops([before], products),
        products,
        StockAnswer(
          products: {'cheddar', 'unt'},
          shops: [
            answer(mapId, {
              'cheddar': StockState.inStock,
              'unt': StockState.inStock,
            }, storeId: 'store:7'),
          ],
        ),
      ).single.availability;

      expect(stockFrom('osm:node:9'), {'unt': StockState.inStock});
      expect(stockFrom('osm:node:5'), {
        'unt': StockState.inStock,
        'cheddar': StockState.inStock,
      });
    });

    test('of a chain is read at each of its shops', () {
      final found = [
        for (final id in ['a', 'b', 'c'])
          ShopLocation(
            shopId: id,
            name: 'Lidl $id',
            latitude: 44.5,
            longitude: 26.2,
            products: [],
            chainId: 'lidl',
          ),
      ];
      final stock = StockAnswer(
        products: {'cheddar', 'lapte'},
        shops: [
          answer('a', {'cheddar': StockState.inStock}),
          answer('b', {'lapte': StockState.inStock}),
        ],
      );

      final shops = withChosenStock(withTargetShops(found, [cheddar]), [cheddar], stock);

      expect(shops.map((shop) => shop.availability['cheddar']), [
        StockState.inStock,
        StockState.notSold,
        null,
      ]);
    });
  });

  test('changing the chosen shop leaves the old one', () {
    const froo = TargetShop(shopId: 'osm:way:2', name: 'Froo', latitude: 44.6, longitude: 26.2);
    final before = withTargetShops(const [], [Product(name: 'lapte', targetShop: mega)]);

    final after = withTargetShops(before, [Product(name: 'lapte', targetShop: froo)]);

    expect(after.single.name, 'Froo');
  });
}
