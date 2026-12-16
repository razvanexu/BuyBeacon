import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';

class ShoppingState {
  final List<ShopLocation> shopLocations;
  final Map<String, ProductCategory> productCategories;
  final bool isLoading;
  final bool hasConnectionError;

  ShoppingState({
    this.shopLocations = const [],
    this.productCategories = const {},
    this.isLoading = false,
    this.hasConnectionError = false,
  });

  bool needsCategory(String product) => productCategories[product]?.isChosen == false;

  ShoppingState copyWith({
    List<ShopLocation>? shopLocations,
    Map<String, ProductCategory>? productCategories,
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
