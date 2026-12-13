import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

Map<String, ShopLocation> closestShopByCategory({
  required Iterable<ShopLocation> shops,
  required Map<String, String> productCategories,
  required LatLng userPosition,
}) {
  final closest = <String, ShopLocation>{};
  final distances = <String, double>{};

  for (final shop in shops) {
    final distance = calculateDistance(userPosition, LatLng(shop.latitude, shop.longitude));
    for (final product in shop.products) {
      final category = _categoryOf(product, productCategories);
      final best = distances[category];
      if (best == null || distance < best) {
        distances[category] = distance;
        closest[category] = shop;
      }
    }
  }
  return closest;
}

Map<ShopLocation, CategoryStyle> highlightedShops({
  required Iterable<ShopLocation> shops,
  required Map<String, String> productCategories,
  required LatLng userPosition,
}) {
  final closest = closestShopByCategory(
    shops: shops,
    productCategories: productCategories,
    userPosition: userPosition,
  );

  final highlighted = <ShopLocation, CategoryStyle>{};
  for (final shop in closest.values.toSet()) {
    final category = shop.products
        .map((product) => _categoryOf(product, productCategories))
        .firstWhere((category) => identical(closest[category], shop));
    highlighted[shop] = CategoryStyle.fromCode(category);
  }
  return highlighted;
}

String _categoryOf(String product, Map<String, String> productCategories) {
  return productCategories[product] ?? CategoryStyle.store.code;
}
