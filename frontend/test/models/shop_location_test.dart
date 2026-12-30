import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('parses discovery source and evidence from backend response', () {
    final shop = ShopLocation.fromMap({
      'storeName': 'Feroneria din cartier',
      'latitude': 44.4,
      'longitude': 26.1,
      'products': ['cuie'],
      'source': 'openstreetmap',
      'matchConfidence': 'CATEGORY_MATCH',
    });

    expect(shop.isOpenStreetMap, isTrue);
    expect(shop.matchConfidence, 'CATEGORY_MATCH');
  });

  test('parses the stock of the company, without the states it does not know', () {
    final shop = ShopLocation.fromMap({
      'shopId': 'osm:node:1',
      'companyStoreId': 'store:7',
      'storeName': 'Colț',
      'latitude': 44.4,
      'longitude': 26.1,
      'products': ['lapte', 'unt', 'paine', 'oua'],
      'source': 'company',
      'availability': {
        'lapte': 'IN_STOCK',
        'unt': 'OLD_STOCK',
        'paine': 'SOLD_HERE',
        'oua': 'RESERVED',
      },
    });

    expect(shop.availability, {
      'lapte': StockState.inStock,
      'unt': StockState.oldStock,
      'paine': StockState.soldHere,
    });
    expect(shop.isCompany, isTrue);
    expect(shop.hasId('store:7'), isTrue);
    expect(shop.hasId('osm:node:1'), isTrue);
    expect(shop.hasId('store:8'), isFalse);
  });

  test('remains compatible with responses that omit the new metadata', () {
    final shop = ShopLocation.fromMap({
      'storeName': 'Magazin',
      'latitude': 44,
      'longitude': 26,
      'products': <String>[],
    });

    expect(shop.source, 'unknown');
    expect(shop.matchConfidence, 'CATEGORY_MATCH');
    expect(shop.availability, isEmpty);
    expect(shop.companyStoreId, isNull);
  });
}
