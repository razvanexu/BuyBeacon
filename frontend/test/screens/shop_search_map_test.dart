import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/screens/shop_search_map.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter_platform_interface/google_maps_flutter_platform_interface.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'fake_maps.dart';
import 'home_screen_test.mocks.dart';

void main() {
  ShopLocation shop(String id, double lat) =>
      ShopLocation(shopId: id, name: 'Lidl $id', latitude: lat, longitude: 26, products: []);

  test('same-name shops are sorted from the user and retain their identities', () {
    final shops = [shop('a', 44.02), shop('b', 44.001)];
    final rows = shopsByDistance(shops, const LatLng(44, 26));
    expect(rows.first.shop.shopId, 'b');
    expect(rows.first.meters, closeTo(111, 1));
    expect(shopsByDistance(shops, const LatLng(44.021, 26)).first.shop.shopId, 'a');
    expect(shops.first.shopId, 'a');
  });

  group('the found shops', () {
    late MockLocationService location;
    StoreChoice? chosen;

    Future<void> open(WidgetTester tester, {bool hasLocation = true}) async {
      final platform = GoogleMapsFlutterPlatform.instance;
      addTearDown(() => GoogleMapsFlutterPlatform.instance = platform);
      GoogleMapsFlutterPlatform.instance = FakeMaps();
      location = MockLocationService();
      chosen = null;
      when(location.userLocation).thenReturn(
        hasLocation
            ? const AppLocation(latitude: 44, longitude: 26, accuracy: 5, isMoving: false)
            : null,
      );
      await tester.pumpWidget(
        ChangeNotifierProvider<LocationService>.value(
          value: location,
          child: MaterialApp(
            home: Scaffold(
              body: ShopSearchMap(
                results: (
                  center: const LatLng(44, 26),
                  shops: [shop('a', 44.02), shop('b', 44.001)],
                  radiusMeters: null,
                ),
                viewport: false,
                nearby: true,
                onSearch: (_) {},
                onChoose: (store) => chosen = store,
              ),
            ),
          ),
        ),
      );
    }

    testWidgets('are chosen from the list or from the map', (tester) async {
      await open(tester);
      expect(find.text('2 magazine'), findsOneWidget);
      expect(find.text('110 m'), findsOneWidget);
      expect(find.text('2,2 km'), findsOneWidget);
      expect(find.textContaining('centrul căutării'), findsNothing);

      await tester.tap(find.text('Lidl b'));
      await tester.pumpAndSettle();
      final pins = tester.widget<ShopMap>(find.byType(ShopMap)).pins;
      expect(pins.map((pin) => pin.look.tone), [PinTone.picked, PinTone.result]);

      pins.last.onTap();
      await tester.pumpAndSettle();
      await tester.tap(find.text('Alege Lidl a'));
      expect(chosen, const StoreChoice.shop('a', 'Lidl a'));
    });

    testWidgets('say where the distances start when the position is unknown', (tester) async {
      await open(tester, hasLocation: false);

      expect(find.textContaining('Distanțe din centrul căutării'), findsOneWidget);
      expect(find.byTooltip('Poziția mea'), findsNothing);
    });

    testWidgets('the two buttons on the map never overlap', (tester) async {
      tester.view
        ..physicalSize = const Size(320, 640)
        ..devicePixelRatio = 1;
      tester.platformDispatcher.textScaleFactorTestValue = 2;
      addTearDown(tester.view.reset);
      addTearDown(tester.platformDispatcher.clearAllTestValues);
      await open(tester);

      final search = tester.getRect(find.widgetWithText(OutlinedButton, 'Caută în această zonă'));
      final locate = tester.getRect(find.byTooltip('Poziția mea'));
      expect(search.overlaps(locate), isFalse);
    });
  });
}
