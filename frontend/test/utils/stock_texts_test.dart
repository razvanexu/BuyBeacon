import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/stock_texts.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const inStock = StockState.inStock;
  const oldStock = StockState.oldStock;
  const soldHere = StockState.soldHere;
  const notSold = StockState.notSold;

  ShopLocation shop(
    String name,
    Map<String, StockState?> stock, {
    double latitude = 44.4518,
    List<String> target = const [],
    List<String> chain = const [],
    String chainId = 'lidl',
  }) => ShopLocation(
    shopId: 'osm:node:$name',
    name: name,
    latitude: latitude,
    longitude: 26.07,
    products: stock.keys.toList(),
    targetProducts: target,
    chainProducts: chain,
    chainId: chain.isEmpty ? null : chainId,
    availability: {for (final MapEntry(:key, :value) in stock.entries) key: ?value},
  );

  group('at a shop', () {
    test('one product is a short sentence', () {
      for (final (state, text) in [
        (inStock, 'Lapte în stoc'),
        (oldStock, 'Lapte, stoc vechi'),
        (soldHere, 'Lapte vândut aici'),
        (notSold, 'Lapte nu se vinde aici'),
        (null, 'Posibil: lapte'),
      ]) {
        final corner = shop('Colț', {'lapte': state});
        expect(stockAtShop(corner, corner.products), text);
      }
      final phones = shop('Colț', {'iPhone 15': inStock});
      expect(stockAtShop(phones, phones.products), 'iPhone 15 în stoc');
    });

    test('several products are grouped, with the stock first', () {
      final corner = shop('Colț', {
        'mere': null,
        'paine': soldHere,
        'lapte': inStock,
        'cuie': notSold,
        'unt': oldStock,
        'oua': inStock,
      });

      expect(
        stockAtShop(corner, corner.products),
        'În stoc: lapte, oua. Stoc vechi: unt. Vândute aici: paine. Posibil: mere. '
        'Nu se vând aici: cuie',
      );
      expect(stockAtShop(corner, ['lapte', 'oua']), 'În stoc: lapte, oua');
    });
  });

  test('distances are short', () {
    expect(shortDistance(3), '0 m');
    expect(shortDistance(204), '200 m');
    expect(shortDistance(994), '990 m');
    expect(shortDistance(996), '1,0 km');
    expect(shortDistance(1240), '1,2 km');
  });
}
