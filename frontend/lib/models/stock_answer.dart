import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';

class StockAnswer {
  final Set<String> products;
  final List<ShopLocation> shops;

  const StockAnswer({this.products = const {}, this.shops = const []});

  StockState? stateAt(String? shopId, String product) {
    if (shopId == null || !products.contains(product)) return null;
    for (final shop in shops) {
      if (!shop.hasId(shopId)) continue;
      return shop.products.contains(product) ? shop.availability[product] : StockState.notSold;
    }
    return null;
  }
}
