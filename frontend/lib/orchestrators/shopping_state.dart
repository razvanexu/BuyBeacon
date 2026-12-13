import 'package:buy_beacon/models/shop_location.dart';

class ShoppingState {
  final List<ShopLocation> shopLocations;
  final Map<String, String> productCategories;
  final bool isLoading;
  final bool hasConnectionError;

  ShoppingState({
    this.shopLocations = const [],
    this.productCategories = const {},
    this.isLoading = false,
    this.hasConnectionError = false,
  });

  ShoppingState copyWith({
    List<ShopLocation>? shopLocations,
    Map<String, String>? productCategories,
    bool? isLoading,
    bool? hasConnectionError,
  }) {
    return ShoppingState(
      shopLocations: shopLocations ?? this.shopLocations,
      productCategories: productCategories ?? this.productCategories,
      isLoading: isLoading ?? this.isLoading,
      hasConnectionError: hasConnectionError ?? this.hasConnectionError,
    );
  }
}
