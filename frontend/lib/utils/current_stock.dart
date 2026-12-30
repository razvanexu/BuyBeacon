import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/target_shops.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

const double _stockRadiusMeters = 2000;

List<ShopLocation> withCurrentStock(
  List<ShopLocation> shops,
  Iterable<Product> products,
  StockAnswer stock,
  LatLng? position,
) {
  final anywhere = {
    for (final product in products)
      if (product.targetShop == null &&
          product.targetChain == null &&
          stock.products.contains(product.name))
        product.name,
  };
  List<String> soldNearby(ShopLocation answer) {
    if (position == null) return const [];
    final distance = calculateDistance(position, LatLng(answer.latitude, answer.longitude));
    return distance > _stockRadiusMeters
        ? const []
        : answer.products.where(anywhere.contains).toList();
  }

  final answers = [...stock.shops];
  final current = <ShopLocation>[];
  for (final shop in shops) {
    final shopId = shop.shopId;
    final index = shopId == null ? -1 : answers.indexWhere((answer) => answer.hasId(shopId));
    final answer = index < 0 ? null : answers.removeAt(index);
    final sold = answer == null ? const <String>[] : soldNearby(answer);
    bool isGone(String product) =>
        anywhere.contains(product) &&
        !sold.contains(product) &&
        (shop.isCompany || shop.availability.containsKey(product));
    final updated = shop.copyWith(
      latitude: shop.isChosen ? null : answer?.latitude,
      longitude: shop.isChosen ? null : answer?.longitude,
      products: [
        for (final product in shop.products)
          if (!isGone(product)) product,
        for (final product in sold)
          if (!shop.products.contains(product)) product,
      ],
      availability: {
        for (final MapEntry(key: product, value: state) in shop.availability.entries)
          if (!anywhere.contains(product)) product: state,
        for (final product in sold) product: ?answer!.availability[product],
      },
    );
    if (updated.products.isNotEmpty) current.add(updated);
  }
  for (final answer in answers) {
    final sold = soldNearby(answer);
    if (sold.isNotEmpty) current.add(answer.copyWith(products: sold));
  }
  return withChosenStock(current, products, stock);
}
