import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';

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
