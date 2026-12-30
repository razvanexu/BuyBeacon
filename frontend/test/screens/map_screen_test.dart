import 'dart:async';

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'home_screen_test.mocks.dart';

void main() {
  testWidgets('a pin says first what is in stock, then the distance', (tester) async {
    final orchestrator = MockShoppingOrchestrator();
    final locationService = MockLocationService();
    when(locationService.userLocation).thenReturn(
      const AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: false),
    );
    when(orchestrator.onStateChanged).thenAnswer((_) => const Stream.empty());
    when(orchestrator.currentState).thenReturn(
      ShoppingState(
        shopLocations: [
          ShopLocation(
            shopId: 'a',
            name: 'Colț',
            latitude: 44.4518,
            longitude: 26.07,
            products: ['lapte'],
            availability: const {'lapte': StockState.inStock},
          ),
          ShopLocation(
            shopId: 'b',
            name: 'Prima',
            latitude: 44.47,
            longitude: 26.07,
            products: ['unt', 'oua'],
            targetProducts: ['unt', 'oua'],
            availability: const {'unt': StockState.inStock, 'oua': StockState.notSold},
          ),
          ShopLocation(
            shopId: 'c',
            name: 'Penny',
            latitude: 44.4545,
            longitude: 26.07,
            products: ['lapte', 'cafea'],
          ),
          ShopLocation(
            shopId: 'd',
            name: 'Firma de departe',
            latitude: 44.4635,
            longitude: 26.07,
            products: ['cafea'],
            availability: const {'cafea': StockState.soldHere},
          ),
          ShopLocation(
            shopId: 'e',
            name: 'Departe',
            latitude: 44.4635,
            longitude: 26.07,
            products: ['cafea'],
          ),
        ],
      ),
    );

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<ShoppingOrchestrator>.value(value: orchestrator),
          ChangeNotifierProvider<LocationService>.value(value: locationService),
          ChangeNotifierProvider(create: (_) => SettingsService()),
        ],
        child: const MaterialApp(home: MapScreen()),
      ),
    );

    final windows = {
      for (final marker in tester.widget<ShopMap>(find.byType(ShopMap)).markers)
        marker.infoWindow.title: marker.infoWindow.snippet,
    };
    expect(windows, {
      'Colț': 'Lapte în stoc · 200 m',
      'Prima · ales de tine': 'În stoc: unt. Nu se vând aici: oua · 2,2 km',
      'Penny': 'Posibil: lapte, cafea · 500 m',
      'Firma de departe': 'Cafea vândut aici · 1,5 km',
    });
  });

  testWidgets('the pin of the shop with the product in stock is coloured when asked', (
    tester,
  ) async {
    FlutterSecureStorage.setMockInitialValues({});
    final orchestrator = MockShoppingOrchestrator();
    final locationService = MockLocationService();
    final settings = SettingsService();
    when(locationService.userLocation).thenReturn(
      const AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: false),
    );
    when(orchestrator.onStateChanged).thenAnswer((_) => const Stream.empty());
    ShopLocation shop(String name, double latitude, StockState? state) => ShopLocation(
      shopId: name,
      name: name,
      latitude: latitude,
      longitude: 26.07,
      products: ['lapte'],
      availability: {'lapte': ?state},
    );
    when(orchestrator.currentState).thenReturn(
      ShoppingState(
        productCategories: const {'lapte': ProductCategory(id: 'fb-2-6', shopGroup: 'fb-2-6')},
        shopLocations: [
          shop('Aproape', 44.451, null),
          shop('Cu stoc', 44.453, StockState.inStock),
        ],
      ),
    );
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<ShoppingOrchestrator>.value(value: orchestrator),
          ChangeNotifierProvider<LocationService>.value(value: locationService),
          ChangeNotifierProvider<SettingsService>.value(value: settings),
        ],
        child: const MaterialApp(home: MapScreen()),
      ),
    );
    Map<String?, BitmapDescriptor> pins() => {
      for (final marker in tester.widget<ShopMap>(find.byType(ShopMap)).markers)
        marker.infoWindow.title: marker.icon,
    };
    final green = BitmapDescriptor.defaultMarkerWithHue(BitmapDescriptor.hueGreen).toJson();
    expect(pins()['Aproape']!.toJson(), green);
    expect(pins()['Cu stoc']!.toJson(), isNot(green));

    await settings.chooseShopPreference(ShopPreference.inStock);
    await tester.pump();

    expect(pins()['Aproape']!.toJson(), isNot(green));
    expect(pins()['Cu stoc']!.toJson(), green);
  });
}
