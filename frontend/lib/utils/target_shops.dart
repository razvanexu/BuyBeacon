import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';

List<ShopLocation> withTargetShops(List<ShopLocation> foundShops, Iterable<Product> products) {
  final targeted = products.where((product) => product.targetShop != null).toList();
  final chainProducts = <String, List<String>>{};
  for (final product in products) {
    final chain = product.targetChain;
    if (chain != null) chainProducts.putIfAbsent(chain.id, () => []).add(product.name);
  }
  if (targeted.isEmpty && chainProducts.isEmpty) return foundShops;

  final names = {
    ...targeted.map((product) => product.name),
    ...chainProducts.values.expand((products) => products),
  };
  final shops = [
    for (final shop in foundShops)
      if (chainProducts.containsKey(shop.chainId) ||
          shop.products.any((product) => !names.contains(product)))
        shop.copyWith(
          products: [
            ...shop.products.where((product) => !names.contains(product)),
            ...?chainProducts[shop.chainId],
          ],
          targetProducts: const [],
          chainProducts: chainProducts[shop.chainId] ?? const [],
        ),
  ];

  for (final product in targeted) {
    final target = product.targetShop!;
    var index = shops.indexWhere((shop) => shop.shopId == target.shopId);
    if (index < 0) {
      index = shops.indexWhere(
        (shop) =>
            shop.shopId == null &&
            shop.latitude == target.latitude &&
            shop.longitude == target.longitude,
      );
    }
    if (index >= 0) {
      final shop = shops[index];
      shops[index] = shop.copyWith(
        shopId: target.shopId,
        products: [...shop.products, product.name],
        targetProducts: [...shop.targetProducts, product.name],
      );
    } else {
      shops.add(
        ShopLocation(
          shopId: target.shopId,
          name: target.name,
          latitude: target.latitude,
          longitude: target.longitude,
          products: [product.name],
          targetProducts: [product.name],
          source: target.shopId.startsWith('osm:') ? 'openstreetmap' : 'google_places',
        ),
      );
    }
  }
  return shops;
}
