import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

enum ProductLabel {
  inStock('În stoc'),
  oldStock('Stoc vechi'),
  soldHere('Vândut aici'),
  possible('Posibil'),
  notSold('Nu se vinde aici');

  final String text;

  const ProductLabel(this.text);

  static ProductLabel of(StockState? state) => switch (state) {
    StockState.inStock => inStock,
    StockState.oldStock => oldStock,
    StockState.soldHere => soldHere,
    StockState.notSold => notSold,
    null => possible,
  };
}

class ProductStatus {
  final ProductLabel label;
  final String? place;

  const ProductStatus(this.label, [this.place]);
}

ProductStatus? productStatus(Product product, List<ShopLocation> shops, LatLng? position) {
  final name = product.name;
  final targetShop = product.targetShop;
  if (targetShop != null) {
    final state = _chosenShop(targetShop.shopId, name, shops)?.availability[name];
    return state == null ? null : ProductStatus(ProductLabel.of(state));
  }

  ShopLocation? best;
  for (final shop in shops) {
    if (!shop.products.contains(name)) continue;
    final chain = product.targetChain;
    if (chain == null ? shop.isChosenFor(name) : shop.chainId != chain.id) continue;
    if (shop.availability[name] == StockState.notSold) continue;
    if (best == null || _isBetter(shop, best, name, position)) best = shop;
  }
  if (best == null) return null;
  return ProductStatus(
    ProductLabel.of(best.availability[name]),
    position == null ? best.name : '${best.name} · ${shortDistance(_distance(best, position))}',
  );
}

ShopLocation? _chosenShop(String shopId, String product, List<ShopLocation> shops) {
  for (final shop in shops) {
    if (shop.targetProducts.contains(product) && shop.hasId(shopId)) return shop;
  }
  return null;
}

bool _isBetter(ShopLocation shop, ShopLocation best, String product, LatLng? position) {
  final label = ProductLabel.of(shop.availability[product]);
  final bestLabel = ProductLabel.of(best.availability[product]);
  if (label != bestLabel) return label.index < bestLabel.index;
  return position != null && _distance(shop, position) < _distance(best, position);
}

double _distance(ShopLocation shop, LatLng position) =>
    calculateDistance(position, LatLng(shop.latitude, shop.longitude));
