import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/utils/pin_icons.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  const food = ProductCategory(id: 'fb-1', shopGroup: 'fb-1');
  const pharmacy = ProductCategory(id: 'hb-1-16', shopGroup: 'hb-1-16');

  ShopLocation shop(
    String id,
    double metersAway,
    List<String> products, {
    List<String> target = const [],
    Map<String, StockState> stock = const {},
  }) => ShopLocation(
    shopId: id,
    name: id,
    latitude: 44.45 + metersAway / 111195,
    longitude: 26.07,
    products: products,
    targetProducts: target,
    availability: stock,
  );

  Map<String, (CategoryStyle, PinTone)> looks(
    List<ShopLocation> shops, {
    ShopPreference preference = ShopPreference.closest,
    String? selected,
  }) => {
    for (final entry in shopsOnMap(
      shops: shops,
      productCategories: const {'lapte': food, 'aspirina': pharmacy},
      userPosition: const LatLng(44.45, 26.07),
      shopPreference: preference,
      selectedKey: selected,
    ))
      entry.shop.key: (entry.look.category, entry.look.tone),
  };

  test('the icon tells the category, the colour tells how close the shop is', () {
    expect(
      looks([
        shop('a', 100, ['lapte']),
        shop('b', 400, ['lapte']),
        shop('c', 700, ['lapte']),
        shop('d', 800, ['aspirina']),
        shop('e', 900, ['necunoscut']),
      ]),
      {
        'a': (CategoryStyle.food, PinTone.closest),
        'b': (CategoryStyle.food, PinTone.near),
        'c': (CategoryStyle.food, PinTone.far),
        'd': (CategoryStyle.pharmacy, PinTone.closest),
        'e': (CategoryStyle.other, PinTone.closest),
      },
    );
  });

  test('a far shop is shown only if it was chosen, has stock or is open', () {
    final shops = [
      shop('a', 100, ['lapte']),
      shop('ales', 3000, ['lapte'], target: ['lapte']),
      shop('stoc', 1500, ['lapte'], stock: {'lapte': StockState.soldHere}),
      shop('departe', 1500, ['lapte']),
    ];

    expect(looks(shops).keys, ['a', 'ales', 'stoc']);
    expect(looks(shops)['ales'], (CategoryStyle.food, PinTone.closest));
    expect(looks(shops, selected: 'departe')['departe'], (CategoryStyle.food, PinTone.far));
  });

  test('the shop with the product in stock is the green one when asked', () {
    final shops = [
      shop('a', 100, ['lapte']),
      shop('b', 300, ['lapte'], stock: {'lapte': StockState.inStock}),
    ];

    expect(looks(shops).values.map((look) => look.$2), [PinTone.closest, PinTone.near]);
    expect(looks(shops, preference: ShopPreference.inStock).values.map((look) => look.$2), [
      PinTone.near,
      PinTone.closest,
    ]);
  });

  testWidgets('a pin is drawn once, in both sizes', (tester) async {
    const look = (category: CategoryStyle.food, tone: PinTone.closest);
    BitmapDescriptor? icon({required bool isSelected}) =>
        PinIcons.find(look, isSelected: isSelected, pixelRatio: 2);
    expect(icon(isSelected: false), isNull);

    await tester.runAsync(() => PinIcons.load({look}, 2));

    final drawn = icon(isSelected: false);
    expect(drawn, isNotNull);
    expect(icon(isSelected: true), isNotNull);
    await tester.runAsync(() => PinIcons.load({look}, 2));
    expect(icon(isSelected: false), same(drawn));
  });
}
