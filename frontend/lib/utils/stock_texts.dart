import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

String? stockInList(Product product, List<ShopLocation> shops, LatLng? position) {
  final name = product.name;
  final targetShop = product.targetShop;
  if (targetShop != null) {
    return switch (_chosenShop(targetShop.shopId, name, shops)?.availability[name]) {
      StockState.inStock => 'În stoc',
      StockState.oldStock => 'Stoc vechi',
      StockState.soldHere => 'Vândut aici',
      StockState.notSold => 'Nu se vinde aici',
      null => null,
    };
  }

  ShopLocation? best;
  for (final shop in shops) {
    if (!shop.products.contains(name)) continue;
    final chain = product.targetChain;
    if (chain == null ? shop.isChosenFor(name) : shop.chainId != chain.id) continue;
    final state = shop.availability[name];
    if (state == null || state == StockState.notSold) continue;
    if (best == null || _isBetter(shop, best, name, position)) best = shop;
  }
  if (best == null) return null;
  final text = switch (best.availability[name]!) {
    StockState.inStock => 'În stoc la ${best.name}',
    StockState.oldStock => 'Stoc vechi la ${best.name}',
    _ => 'Se vinde la ${best.name}',
  };
  return position == null ? text : '$text · ${shortDistance(_distance(best, position))}';
}

ShopLocation? _chosenShop(String shopId, String product, List<ShopLocation> shops) {
  for (final shop in shops) {
    if (shop.targetProducts.contains(product) && shop.hasId(shopId)) return shop;
  }
  return null;
}

bool _isBetter(ShopLocation shop, ShopLocation best, String product, LatLng? position) {
  final states = shop.availability[product]!.index.compareTo(best.availability[product]!.index);
  if (states != 0) return states < 0;
  return position != null && _distance(shop, position) < _distance(best, position);
}

double _distance(ShopLocation shop, LatLng position) =>
    calculateDistance(position, LatLng(shop.latitude, shop.longitude));

String chosenShopTitle(String shopName) => '$shopName · ales de tine';

String stockAtShop(ShopLocation shop, List<String> products) =>
    stockText({for (final product in products) product: shop.availability[product]});

String stockText(Map<String, StockState?> products) {
  if (products.length == 1) {
    final MapEntry(key: product, value: state) = products.entries.single;
    return switch (state) {
      StockState.inStock => '${_capitalized(product)} în stoc',
      StockState.oldStock => '${_capitalized(product)}, stoc vechi',
      StockState.soldHere => '${_capitalized(product)} vândut aici',
      StockState.notSold => '${_capitalized(product)} nu se vinde aici',
      null => 'Posibil: $product',
    };
  }
  final parts = <String>[];
  for (final (state, label) in [
    (StockState.inStock, 'În stoc'),
    (StockState.oldStock, 'Stoc vechi'),
    (StockState.soldHere, 'Vândute aici'),
    (null, 'Posibil'),
    (StockState.notSold, 'Nu se vând aici'),
  ]) {
    final names = products.keys.where((product) => products[product] == state);
    if (names.isNotEmpty) parts.add('$label: ${names.join(', ')}');
  }
  return parts.join('. ');
}

String _capitalized(String name) {
  final isStyled = name.length > 1 && name[1] != name[1].toLowerCase();
  return isStyled ? name : name[0].toUpperCase() + name.substring(1);
}
