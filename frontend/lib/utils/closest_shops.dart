import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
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
    required List<String> products,
  }) : groupByProduct = {for (final product in products) product: key},
       isTarget = true;

  List<String> get products => groupByProduct.keys.toList();

  List<String> get shopGroups => groupByProduct.values.toSet().toList()..sort();
}

List<ShopHighlight> closestShopHighlights({
  required Iterable<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
}) {
  final shopByProduct = <String, ShopLocation>{};
  for (final shop in _closestFirst(shops, userPosition)) {
    for (final product in shop.products) {
      if (shop.isChosenFor(product)) continue;
      shopByProduct.putIfAbsent(product, () => shop);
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
        products: shop.targetProducts,
      ),
    );
  }
  for (final shop in _closestShopByChain(shops, userPosition).values) {
    highlights.add(
      ShopHighlight._chosen(
        shop: shop,
        style: CategoryStyle.fromCategoryId(productCategories[shop.chainProducts.first]?.id),
        key: 'chain:${shop.chainId}',
        products: shop.chainProducts,
      ),
    );
  }
  return highlights;
}

List<ShopLocation> _closestFirst(Iterable<ShopLocation> shops, LatLng userPosition) {
  double distanceTo(ShopLocation shop) =>
      calculateDistance(userPosition, LatLng(shop.latitude, shop.longitude));

  return shops.toList()..sort((a, b) => distanceTo(a).compareTo(distanceTo(b)));
}

Map<String, ShopLocation> _closestShopByChain(
  Iterable<ShopLocation> shops,
  LatLng userPosition,
) {
  final closest = <String, ShopLocation>{};
  for (final shop in _closestFirst(shops, userPosition)) {
    final chainId = shop.chainId;
    if (chainId != null && shop.chainProducts.isNotEmpty) closest.putIfAbsent(chainId, () => shop);
  }
  return closest;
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
