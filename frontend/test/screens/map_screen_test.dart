import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/product_label_chip.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter_platform_interface/google_maps_flutter_platform_interface.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'fake_maps.dart';
import 'home_screen_test.mocks.dart';

class _FakeLocation extends ChangeNotifier implements LocationService {
  AppLocation? _location;

  @override
  AppLocation? get userLocation => _location;

  void moveTo(double latitude) {
    _location = AppLocation(latitude: latitude, longitude: 26.07, accuracy: 5, isMoving: false);
    notifyListeners();
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  const address = 'Date magazine © OpenStreetMap contributors';

  late FakeMaps maps;
  late _FakeLocation location;
  late MockShoppingOrchestrator orchestrator;

  setUp(() {
    final platform = GoogleMapsFlutterPlatform.instance;
    addTearDown(() => GoogleMapsFlutterPlatform.instance = platform);
    GoogleMapsFlutterPlatform.instance = maps = FakeMaps();
    location = _FakeLocation();
    orchestrator = MockShoppingOrchestrator();
    when(orchestrator.onStateChanged).thenAnswer((_) => const Stream.empty());
    when(orchestrator.currentState).thenReturn(
      ShoppingState(
        shopLocations: [
          ShopLocation(
            shopId: 'a',
            name: 'Colț',
            latitude: 44.4518,
            longitude: 26.07,
            products: ['mere', 'oua', 'lapte'],
            targetProducts: ['lapte'],
            availability: const {'lapte': StockState.inStock, 'oua': StockState.notSold},
            source: 'openstreetmap',
          ),
          ShopLocation(
            shopId: 'b',
            name: 'Penny',
            latitude: 44.4545,
            longitude: 26.07,
            products: ['mere'],
          ),
        ],
      ),
    );
  });

  Future<void> open(WidgetTester tester, {double? latitude = 44.45}) async {
    if (latitude != null) location.moveTo(latitude);
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<ShoppingOrchestrator>.value(value: orchestrator),
          ChangeNotifierProvider<LocationService>.value(value: location),
          ChangeNotifierProvider(create: (_) => SettingsService()),
        ],
        child: const MaterialApp(home: MapScreen()),
      ),
    );
    await tester.pump();
    maps.cameraMoves.clear();
  }

  ShopPin pin(WidgetTester tester, String id) =>
      tester.widget<ShopMap>(find.byType(ShopMap)).pins.firstWhere((pin) => pin.id == id);

  testWidgets('waits for the position of the user', (tester) async {
    await open(tester, latitude: null);
    expect(find.text('Se caută poziția ta...'), findsOneWidget);

    location.moveTo(44.45);
    await tester.pump();
    expect(find.byType(ShopMap), findsOneWidget);
  });

  testWidgets('a pin opens the shop with its products, what is in stock first', (tester) async {
    await open(tester);
    expect(find.text('Cel mai apropiat sau ales'), findsOneWidget);
    expect(find.text(address), findsOneWidget);

    pin(tester, 'a').onTap();
    await tester.pump();

    expect(pin(tester, 'a').isSelected, isTrue);
    expect(pin(tester, 'b').isSelected, isFalse);
    expect(find.text('Colț'), findsOneWidget);
    expect(find.text('200 m · Ales de tine'), findsOneWidget);
    expect(find.text('Cel mai apropiat sau ales'), findsNothing);
    expect(find.text(address), findsOneWidget);
    final labels = tester.widgetList<ProductLabelChip>(find.byType(ProductLabelChip));
    expect(labels.map((chip) => chip.label.text), ['În stoc', 'Posibil', 'Nu se vinde aici']);
    expect(
      tester.getTopLeft(find.text('lapte')).dy,
      lessThan(tester.getTopLeft(find.text('mere')).dy),
    );

    await tester.ensureVisible(find.byTooltip('Închide'));
    await tester.tap(find.byTooltip('Închide'));
    await tester.pump();

    expect(find.text('Colț'), findsNothing);
    expect(find.text('Cel mai apropiat sau ales'), findsOneWidget);
  });

  testWidgets('follows the user until the map is moved', (tester) async {
    await open(tester);
    final map = find.byType(ShopMap);

    location.moveTo(44.451);
    expect(maps.cameraMoves, hasLength(1));
    location.moveTo(44.451);
    expect(maps.cameraMoves, hasLength(1));

    final touch = await tester.startGesture(tester.getCenter(map));
    await touch.moveBy(const Offset(5, 0));
    await touch.up();
    location.moveTo(44.452);
    expect(maps.cameraMoves, hasLength(2));

    await tester.drag(map, const Offset(60, 0), warnIfMissed: false);
    location.moveTo(44.453);
    expect(maps.cameraMoves, hasLength(2));

    await tester.tap(find.byTooltip('Poziția mea'));
    expect(maps.cameraMoves, hasLength(3));
    location.moveTo(44.454);
    expect(maps.cameraMoves, hasLength(4));
  });

  testWidgets('stays at an open shop, then follows the user again', (tester) async {
    await open(tester);

    pin(tester, 'a').onTap();
    await tester.pump();
    location.moveTo(44.451);
    expect(maps.cameraMoves, isEmpty);

    await tester.tap(find.byTooltip('Închide'));
    await tester.pump();
    location.moveTo(44.452);
    expect(maps.cameraMoves, hasLength(1));
  });

  testWidgets('a map moved while a shop was open stays where it is', (tester) async {
    await open(tester);

    pin(tester, 'a').onTap();
    await tester.pump();
    await tester.drag(find.byType(ShopMap), const Offset(60, 0), warnIfMissed: false);
    await tester.tap(find.byTooltip('Închide'));
    await tester.pump();
    location.moveTo(44.452);

    expect(maps.cameraMoves, isEmpty);
  });

  testWidgets('everything fits on a narrow screen with large text', (tester) async {
    tester.view
      ..physicalSize = const Size(320, 640)
      ..devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await open(tester);

    pin(tester, 'a').onTap();
    await tester.pump();

    expect(find.text('Colț'), findsOneWidget);
    expect(tester.getSize(find.byType(ShopMap)).height, greaterThan(200));
  });
}
