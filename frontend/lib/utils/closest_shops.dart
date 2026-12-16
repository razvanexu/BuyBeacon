import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

const String _unknownGroup = 'unknown';

class ShopHighlight {
  final ShopLocation shop;
  final CategoryStyle style;
  final List<String> shopGroups;
  final List<String> products;
  final bool isTarget;

  const ShopHighlight({
    required this.shop,
    required this.style,
    required this.shopGroups,
    required this.products,
    this.isTarget = false,
  });
}

Map<String, ShopLocation> closestShopByGroup({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
}) {
  final closest = <String, ShopLocation>{};
  final distances = <String, double>{};

  for (final shop in shops) {
    final distance = calculateDistance(userPosition, LatLng(shop.latitude, shop.longitude));
    for (final product in shop.products) {
      if (shop.targetProducts.contains(product)) continue;
      final group = _groupOf(product, productCategories);
      final best = distances[group];
      if (best == null || distance < best) {
        distances[group] = distance;
        closest[group] = shop;
      }
    }
  }
  return closest;
}

List<ShopHighlight> closestShopHighlights({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
}) {
  final closest = closestShopByGroup(
    shops: shops,
    productCategories: productCategories,
    userPosition: userPosition,
  );

  final highlights = <ShopHighlight>[];
  for (final shop in closest.values.toSet()) {
    final productsByStyle = <CategoryStyle, List<String>>{};
    for (final product in shop.products) {
      if (shop.targetProducts.contains(product)) continue;
      if (!identical(closest[_groupOf(product, productCategories)], shop)) continue;
      final style = CategoryStyle.fromCategoryId(productCategories[product]?.id);
      productsByStyle.putIfAbsent(style, () => []).add(product);
    }
    for (final MapEntry(key: style, value: products) in productsByStyle.entries) {
      highlights.add(
        ShopHighlight(
          shop: shop,
          style: style,
          shopGroups: products
              .map((product) => _groupOf(product, productCategories))
              .toSet()
              .toList()
            ..sort(),
          products: products,
        ),
      );
    }
  }
  for (final shop in shops) {
    if (shop.targetProducts.isEmpty) continue;
    highlights.add(
      ShopHighlight(
        shop: shop,
        style: CategoryStyle.fromCategoryId(productCategories[shop.targetProducts.first]?.id),
        shopGroups: ['target:${shop.shopId}'],
        products: shop.targetProducts,
        isTarget: true,
      ),
    );
  }
  return highlights;
}

Map<ShopLocation, CategoryStyle> highlightedShops({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
}) {
  final styles = <ShopLocation, CategoryStyle>{};
  final highlights = closestShopHighlights(
    shops: shops,
    productCategories: productCategories,
    userPosition: userPosition,
  );
  for (final highlight in highlights) {
    styles.putIfAbsent(highlight.shop, () => highlight.style);
  }
  return styles;
}

String _groupOf(String product, Map<String, ProductCategory> productCategories) {
  return productCategories[product]?.shopGroup ?? _unknownGroup;
}
