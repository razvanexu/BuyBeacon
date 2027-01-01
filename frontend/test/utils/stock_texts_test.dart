import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/stock_texts.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const inStock = StockState.inStock;
  const oldStock = StockState.oldStock;
  const soldHere = StockState.soldHere;
  const notSold = StockState.notSold;

  group('at a shop', () {
    test('one product is a short sentence', () {
      for (final (state, text) in [
        (inStock, 'Lapte în stoc'),
        (oldStock, 'Lapte, stoc vechi'),
        (soldHere, 'Lapte vândut aici'),
        (notSold, 'Lapte nu se vinde aici'),
        (null, 'Posibil: lapte'),
      ]) {
        expect(stockText({'lapte': state}), text);
      }
      expect(stockText({'iPhone 15': inStock}), 'iPhone 15 în stoc');
    });

    test('several products are grouped, with the stock first', () {
      expect(
        stockText({
          'mere': null,
          'paine': soldHere,
          'lapte': inStock,
          'cuie': notSold,
          'unt': oldStock,
          'oua': inStock,
        }),
        'În stoc: lapte, oua. Stoc vechi: unt. Vândute aici: paine. Posibil: mere. '
        'Nu se vând aici: cuie',
      );
      expect(stockText({'lapte': inStock, 'oua': inStock}), 'În stoc: lapte, oua');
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
