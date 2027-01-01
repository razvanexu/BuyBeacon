import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/closest_shops.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:flutter/painting.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

const double nearRadiusMeters = 500;
const double visibleRadiusMeters = 1000;

enum PinTone {
  far(AppColors.pinFar, AppColors.surface),
  near(AppColors.pinNear, AppColors.ink),
  closest(AppColors.pinClosest, AppColors.surface),
  result(AppColors.pinResult, AppColors.surface),
  picked(AppColors.pinPicked, AppColors.surface);

  final Color color;
  final Color iconColor;

  const PinTone(this.color, this.iconColor);
}

typedef PinLook = ({CategoryStyle category, PinTone tone});

typedef ShopOnMap = ({ShopLocation shop, double distance, PinLook look});

List<ShopOnMap> shopsOnMap({
  required List<ShopLocation> shops,
  required Map<String, ProductCategory> productCategories,
  required LatLng userPosition,
  required ShopPreference shopPreference,
  String? selectedKey,
}) {
  final visible = [
    for (final shop in shops)
      if (calculateDistance(userPosition, LatLng(shop.latitude, shop.longitude)) case final distance
          when distance <= visibleRadiusMeters ||
              shop.isChosen ||
              shop.hasKnownStock ||
              shop.key == selectedKey)
        (shop: shop, distance: distance),
  ];
  final highlighted = highlightedShops(
    shops: visible.map((entry) => entry.shop),
    productCategories: productCategories,
    userPosition: userPosition,
    preferStockWithin: shopPreference == ShopPreference.inStock ? nearRadiusMeters : 0,
  );
  return [
    for (final (:shop, :distance) in visible)
      (
        shop: shop,
        distance: distance,
        look: (
          category:
              highlighted[shop] ??
              CategoryStyle.fromCategoryId(productCategories[shop.products.firstOrNull]?.id),
          tone: highlighted.containsKey(shop)
              ? PinTone.closest
              : distance <= nearRadiusMeters
              ? PinTone.near
              : PinTone.far,
        ),
      ),
  ];
}
