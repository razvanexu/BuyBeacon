import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/closest_shops.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  const user = LatLng(44.45, 26.07);
  const categories = {
    'paine': ProductCategory(id: 'fb-2-1-3', shopGroup: 'fb-2-1'),
    'lapte': ProductCategory(id: 'fb-2-6-9', shopGroup: 'fb-2-6'),
    'iaurt': ProductCategory(id: 'fb-2-6-8', shopGroup: 'fb-2-6'),
    'baterie': ProductCategory(id: 'el-1', shopGroup: 'el'),
    'aspirina': ProductCategory(id: 'hb-1-16', shopGroup: 'hb-1-16'),
  };

  ShopLocation shop(String name, double offset, List<String> products) => ShopLocation(
    name: name,
    latitude: user.latitude + offset,
    longitude: user.longitude,
    products: products,
  );

  group('closestShopHighlights', () {
    List<(String, CategoryStyle, List<String>, List<String>)> highlights(List<ShopLocation> shops) {
      return closestShopHighlights(
        shops: shops,
        productCategories: categories,
        userPosition: user,
      ).map((h) => (h.shop.name, h.style, h.shopGroups, h.products)).toList();
    }

    test('food groups with different closest shops stay apart', () {
      final result = highlights([
        shop('Bakery', 0.001, ['paine']),
        shop('Grocery', 0.002, ['lapte', 'paine', 'iaurt']),
      ]);

      expect(result, hasLength(2));
      expect(result[0].$1, 'Bakery');
      expect(result[0].$4, ['paine']);
      expect(result[1].$1, 'Grocery');
      expect(result[1].$3, ['fb-2-6']);
      expect(result[1].$4, ['lapte', 'iaurt']);
    });

    test('food groups with the same closest shop are joined', () {
      final result = highlights([
        shop('Grocery', 0.001, ['lapte', 'paine']),
      ]);

      expect(result, hasLength(1));
      expect(result[0].$3, ['fb-2-1', 'fb-2-6']);
      expect(result[0].$4, ['lapte', 'paine']);
    });

    test('the closest shop of each group is picked', () {
      final result = highlights([
        shop('Far grocery', 0.003, ['paine']),
        shop('Near grocery', 0.001, ['paine']),
        shop('Electronics', 0.004, ['baterie']),
      ]);

      expect({for (final h in result) h.$1: h.$3}, {
        'Near grocery': ['fb-2-1'],
        'Electronics': ['el'],
      });
    });

    test('products without a known category stay together', () {
      final result = highlights([
        shop('Corner shop', 0.001, ['ceva', 'altceva']),
      ]);

      expect(result.single.$3, ['unknown']);
      expect(result.single.$4, ['ceva', 'altceva']);
    });

    test('without shops there is nothing to show', () {
      expect(highlights([]), isEmpty);
    });

    test('a shop with only a part of a group does not hide the other products', () {
      final result = closestShopHighlights(
        shops: [
          shop('Company store', 0.001, ['lapte']),
          shop('Grocery', 0.002, ['paine', 'lapte', 'iaurt']),
          shop('Far grocery', 0.003, ['paine', 'lapte', 'iaurt']),
        ],
        productCategories: categories,
        userPosition: user,
      );

      expect({for (final h in result) h.shop.name: h.products}, {
        'Company store': ['lapte'],
        'Grocery': ['paine', 'iaurt'],
      });
      expect(result.last.shopGroups, ['fb-2-1', 'fb-2-6']);
    });

    test('each shop has its own key', () {
      final result = closestShopHighlights(
        shops: [
          shop('Grocery', 0.001, ['lapte']),
          shop('Grocery', 0.002, ['iaurt']),
        ],
        productCategories: categories,
        userPosition: user,
      );

      expect(result.map((h) => h.key).toSet(), hasLength(2));
    });

    test('different main categories stay apart in the same shop', () {
      final result = highlights([
        shop('Mixed', 0.001, ['lapte', 'baterie']),
      ]);

      expect(result.map((h) => h.$2), [CategoryStyle.food, CategoryStyle.electronics]);
    });
  });

  test('two colours of the same shop never share a key', () {
    final result = closestShopHighlights(
      shops: [
        shop('Mixed', 0.001, ['roman', 'chitara']),
      ],
      productCategories: const {
        'roman': ProductCategory(id: 'me-1-3', shopGroup: 'me'),
        'chitara': ProductCategory(id: 'me-7', shopGroup: 'me'),
      },
      userPosition: user,
    );

    expect(result.map((h) => h.style), [CategoryStyle.books, CategoryStyle.other]);
    expect(result.map((h) => h.key).toSet(), hasLength(2));
  });

  group('chosen shops', () {
    final chosen = ShopLocation(
      shopId: 'osm:node:1',
      name: 'Chosen',
      latitude: user.latitude + 0.05,
      longitude: user.longitude,
      products: ['iaurt', 'paine'],
      targetProducts: ['iaurt'],
    );

    test('are highlighted even if another shop of the group is closer', () {
      final result = closestShopHighlights(
        shops: [shop('Grocery', 0.001, ['lapte', 'paine']), chosen],
        productCategories: categories,
        userPosition: user,
      );

      expect(result.map((h) => (h.shop.name, h.isTarget)), [('Grocery', false), ('Chosen', true)]);
      expect(result.last.products, ['iaurt']);
      expect(result.last.key, 'target:osm:node:1');
      expect(result.last.style, CategoryStyle.food);
    });

    test('can also be the closest shop for other products', () {
      final result = closestShopHighlights(
        shops: [chosen],
        productCategories: categories,
        userPosition: user,
      );

      expect(result.map((h) => h.products), [
        ['paine'],
        ['iaurt'],
      ]);
    });
  });

  test('only the closest shop of a chosen chain is highlighted', () {
    ShopLocation lidl(String name, double offset) => ShopLocation(
      name: name,
      latitude: user.latitude + offset,
      longitude: user.longitude,
      products: ['lapte', 'iaurt'],
      chainProducts: ['lapte', 'iaurt'],
      chainId: 'lidl',
    );

    final result = closestShopHighlights(
      shops: [lidl('Far Lidl', 0.01), shop('Grocery', 0.001, ['paine']), lidl('Near Lidl', 0.005)],
      productCategories: categories,
      userPosition: user,
    );

    expect(result.map((h) => (h.shop.name, h.isTarget)), [('Grocery', false), ('Near Lidl', true)]);
    expect(result.last.shopGroups, ['chain:lidl']);
    expect(result.last.products, ['lapte', 'iaurt']);
    expect(result.last.style, CategoryStyle.food);
  });

  group('when shops with the product in stock are preferred', () {
    ShopLocation withStock(
      String name,
      double offset,
      Map<String, StockState?> products, {
      String? chainId,
    }) => ShopLocation(
      name: name,
      latitude: user.latitude + offset,
      longitude: user.longitude,
      products: products.keys.toList(),
      chainProducts: chainId == null ? const [] : products.keys.toList(),
      chainId: chainId,
      availability: {
        for (final MapEntry(key: product, value: state) in products.entries) product: ?state,
      },
    );

    Map<String, List<String>> chosen(List<ShopLocation> shops) => {
      for (final highlight in closestShopHighlights(
        shops: shops,
        productCategories: categories,
        userPosition: user,
        preferStockWithin: 500,
      ))
        highlight.shop.name: highlight.products,
    };

    test('each product goes to the closest one that has it in stock', () {
      expect(
        chosen([
          withStock('Far', 0.004, {'lapte': StockState.inStock}),
          withStock('Stocked', 0.003, {'lapte': StockState.inStock, 'iaurt': StockState.soldHere}),
          withStock('Close', 0.001, {'lapte': null, 'iaurt': null}),
        ]),
        {
          'Stocked': ['lapte'],
          'Close': ['iaurt'],
        },
      );
    });

    test('without stock nearby the closest shop is used', () {
      expect(
        chosen([
          withStock('Too far', 0.005, {'lapte': StockState.inStock}),
          withStock('Old', 0.002, {'lapte': StockState.oldStock}),
          withStock('Close', 0.001, {'lapte': null}),
        ]),
        {
          'Close': ['lapte'],
        },
      );
    });

    test('a chosen chain is shown at its closest branch with stock', () {
      expect(
        chosen([
          withStock('Close branch', 0.001, {'lapte': StockState.soldHere}, chainId: 'mega'),
          withStock('Stocked branch', 0.002, {'lapte': StockState.inStock}, chainId: 'mega'),
        ]),
        {
          'Stocked branch': ['lapte'],
        },
      );
    });

    test('each product of a chosen chain goes to its own branch', () {
      expect(
        chosen([
          withStock(
            'Close branch',
            0.001,
            {'lapte': StockState.soldHere, 'iaurt': StockState.soldHere},
            chainId: 'mega',
          ),
          withStock(
            'Stocked branch',
            0.002,
            {'lapte': StockState.inStock, 'iaurt': StockState.notSold},
            chainId: 'mega',
          ),
        ]),
        {
          'Stocked branch': ['lapte'],
          'Close branch': ['iaurt'],
        },
      );
    });
  });

  group('highlightedShops', () {
    test('highlights only the closest shop of each group', () {
      final nearGrocery = shop('Near grocery', 0.001, ['paine', 'lapte']);
      final farGrocery = shop('Far grocery', 0.002, ['paine', 'lapte']);
      final pharmacy = shop('Pharmacy', 0.003, ['aspirina']);

      final result = highlightedShops(
        shops: [nearGrocery, farGrocery, pharmacy],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {
        nearGrocery: CategoryStyle.food,
        pharmacy: CategoryStyle.pharmacy,
      });
    });

    test('a shop closest for several groups takes the first one in the list', () {
      final mixed = shop('Mixed', 0.001, ['baterie', 'paine']);

      final result = highlightedShops(
        shops: [mixed],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {mixed: CategoryStyle.electronics});
    });

    test('skips a group for which another shop is closer', () {
      final mixed = shop('Mixed', 0.002, ['baterie', 'paine']);
      final electronics = shop('Electronics', 0.001, ['baterie']);

      final result = highlightedShops(
        shops: [mixed, electronics],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {
        mixed: CategoryStyle.food,
        electronics: CategoryStyle.electronics,
      });
    });
  });
}
