import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/utils/closest_shops.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  const user = LatLng(44.45, 26.07);
  const categories = {
    'paine': 'supermarket',
    'lapte': 'supermarket',
    'baterie': 'electronics_store',
    'aspirina': 'pharmacy',
  };

  ShopLocation shop(String name, double offset, List<String> products) => ShopLocation(
    name: name,
    latitude: user.latitude + offset,
    longitude: user.longitude,
    products: products,
  );

  group('closestShopByCategory', () {
    test('picks the closest shop of each category', () {
      final farGrocery = shop('Far grocery', 0.003, ['paine']);
      final nearGrocery = shop('Near grocery', 0.001, ['paine']);
      final electronics = shop('Electronics', 0.004, ['baterie']);

      final result = closestShopByCategory(
        shops: [farGrocery, nearGrocery, electronics],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {'supermarket': nearGrocery, 'electronics_store': electronics});
    });

    test('puts products without a known category under store', () {
      final unknown = shop('Corner shop', 0.001, ['ceva']);

      final result = closestShopByCategory(
        shops: [unknown],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {'store': unknown});
    });

    test('returns nothing when there are no shops', () {
      final result = closestShopByCategory(
        shops: const [],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, isEmpty);
    });
  });

  group('highlightedShops', () {
    test('highlights only the closest shop of each category', () {
      final nearGrocery = shop('Near grocery', 0.001, ['paine', 'lapte']);
      final farGrocery = shop('Far grocery', 0.002, ['paine', 'lapte']);
      final pharmacy = shop('Pharmacy', 0.003, ['aspirina']);

      final result = highlightedShops(
        shops: [nearGrocery, farGrocery, pharmacy],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {
        nearGrocery: CategoryStyle.supermarket,
        pharmacy: CategoryStyle.pharmacy,
      });
    });

    test('a shop closest for several categories takes the first one in the list', () {
      final mixed = shop('Mixed', 0.001, ['baterie', 'paine']);

      final result = highlightedShops(
        shops: [mixed],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {mixed: CategoryStyle.electronicsStore});
    });

    test('skips a category for which another shop is closer', () {
      final mixed = shop('Mixed', 0.002, ['baterie', 'paine']);
      final electronics = shop('Electronics', 0.001, ['baterie']);

      final result = highlightedShops(
        shops: [mixed, electronics],
        productCategories: categories,
        userPosition: user,
      );

      expect(result, {
        mixed: CategoryStyle.supermarket,
        electronics: CategoryStyle.electronicsStore,
      });
    });
  });
}
