import 'package:buy_beacon/models/product.dart';

class StoreChoice {
  final String? shopId;
  final String? chainId;
  final String? _name;

  const StoreChoice.anywhere() : shopId = null, chainId = null, _name = null;

  const StoreChoice.shop(String id, String name) : shopId = id, chainId = null, _name = name;

  const StoreChoice.chain(String id, String name) : shopId = null, chainId = id, _name = name;

  factory StoreChoice.of(Product product) {
    final shop = product.targetShop;
    if (shop != null) return StoreChoice.shop(shop.shopId, shop.name);
    final chain = product.targetChain;
    if (chain != null) return StoreChoice.chain(chain.id, chain.name);
    return const StoreChoice.anywhere();
  }

  bool get isAnywhere => shopId == null && chainId == null;

  bool get isChain => chainId != null;

  String get label => isAnywhere
      ? 'Orice magazin'
      : isChain
      ? 'Orice $_name'
      : _name!;

  @override
  bool operator ==(Object other) =>
      other is StoreChoice && other.shopId == shopId && other.chainId == chainId;

  @override
  int get hashCode => Object.hash(shopId, chainId);
}
