import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

const String _unknownGroup = 'unknown';

class ShopHighlight {
  final ShopLocation shop;
  final CategoryStyle style;
  final Map<String, String> groupByProduct;
  final String key;
  final bool isTarget;

  ShopHighlight._closest({required this.shop, required this.style, required this.groupByProduct})
    : key = '${shop.key}|${style.name}',
      isTarget = false;

  ShopHighlight._chosen({
    required this.shop,
    required this.style,
    required this.key,
    required String group,
    required List<String> products,
  }) : groupByProduct = {for (final product in products) product: group},
       isTarget = true;

  List<String> get products => groupByProduct.keys.toList();

  List<String> get shopGroups => groupByProduct.values.toSet().toList()..sort();
}

List<ShopHighlight> closestShopHighlights({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
  double preferStockWithin = 0,
}) {
  final shopByProduct = <String, ShopLocation>{};
  final branchByProduct = <String, ShopLocation>{};
  final closestFirst = _closestFirst(shops, userPosition);
  for (final (candidates, needsStock) in [
    (closestFirst.where((shop) => _distance(shop, userPosition) < preferStockWithin), true),
    (closestFirst, false),
  ]) {
    for (final shop in candidates) {
      for (final product in shop.products) {
        if (shop.targetProducts.contains(product)) continue;
        if (needsStock && shop.availability[product] != StockState.inStock) continue;
        final chosen = shop.chainProducts.contains(product) ? branchByProduct : shopByProduct;
        chosen.putIfAbsent(product, () => shop);
      }
    }
  }

  final highlights = <ShopHighlight>[];
  for (final shop in shopByProduct.values.toSet()) {
    final groupsByStyle = <CategoryStyle, Map<String, String>>{};
    for (final product in shop.products) {
      if (!identical(shopByProduct[product], shop)) continue;
      final style = CategoryStyle.fromCategoryId(productCategories[product]?.id);
      groupsByStyle.putIfAbsent(style, () => {})[product] = _groupOf(product, productCategories);
    }
    for (final MapEntry(key: style, value: groupByProduct) in groupsByStyle.entries) {
      highlights.add(
        ShopHighlight._closest(shop: shop, style: style, groupByProduct: groupByProduct),
      );
    }
  }
  for (final shop in shops) {
    if (shop.targetProducts.isEmpty) continue;
    highlights.add(
      ShopHighlight._chosen(
        shop: shop,
        style: CategoryStyle.fromCategoryId(productCategories[shop.targetProducts.first]?.id),
        key: 'target:${shop.shopId}',
        group: 'target:${shop.shopId}',
        products: shop.targetProducts,
      ),
    );
  }
  for (final shop in branchByProduct.values.toSet()) {
    final products = shop.chainProducts
        .where((product) => identical(branchByProduct[product], shop))
        .toList();
    highlights.add(
      ShopHighlight._chosen(
        shop: shop,
        style: CategoryStyle.fromCategoryId(productCategories[products.first]?.id),
        key: 'chain:${shop.chainId}|${shop.key}',
        group: 'chain:${shop.chainId}',
        products: products,
      ),
    );
  }
  return highlights;
}

double _distance(ShopLocation shop, LatLng userPosition) =>
    calculateDistance(userPosition, LatLng(shop.latitude, shop.longitude));

List<ShopLocation> _closestFirst(Iterable<ShopLocation> shops, LatLng userPosition) {
  return shops.toList()
    ..sort((a, b) => _distance(a, userPosition).compareTo(_distance(b, userPosition)));
}

Map<ShopLocation, CategoryStyle> highlightedShops({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
  double preferStockWithin = 0,
}) {
  final styles = <ShopLocation, CategoryStyle>{};
  final highlights = closestShopHighlights(
    shops: shops,
    productCategories: productCategories,
    userPosition: userPosition,
    preferStockWithin: preferStockWithin,
  );
  for (final highlight in highlights) {
    styles.putIfAbsent(highlight.shop, () => highlight.style);
  }
  return styles;
}

String _groupOf(String product, Map<String, ProductCategory> productCategories) {
  return productCategories[product]?.shopGroup ?? _unknownGroup;
}
