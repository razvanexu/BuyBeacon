import 'dart:async';
import 'dart:collection';
import 'dart:io';

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/session.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/category_picker_screen.dart';
import 'package:buy_beacon/screens/home_screen.dart';
import 'package:buy_beacon/screens/target_shop_screen.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/session_store.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'home_screen_test.mocks.dart';

// We now need to mock the orchestrator as well.
@GenerateMocks([ProductProvider, ShoppingOrchestrator, LocationService])
void main() {
  const food = ProductCategory(id: 'fb-1-3', shopGroup: 'fb-1-3');

  late MockProductProvider mockProductProvider;
  late MockShoppingOrchestrator mockShoppingOrchestrator;
  late MockLocationService mockLocationService;
  late GuestService guestService;
  late SessionService sessionService;
  late SettingsService settingsService;
  late StreamController<ShoppingState> orchestratorStreamController;

  setUp(() {
    mockProductProvider = MockProductProvider();
    mockShoppingOrchestrator = MockShoppingOrchestrator();
    mockLocationService = MockLocationService();
    FlutterSecureStorage.setMockInitialValues({'guest_max_products': '3'});
    guestService = GuestService();
    sessionService = SessionService();
    settingsService = SettingsService();
    orchestratorStreamController = StreamController<ShoppingState>.broadcast();

    // Set up default behaviors for the mocks.
    when(mockProductProvider.isInitialized).thenReturn(true);
    when(mockProductProvider.movableGuestProducts).thenReturn(0);
    when(mockProductProvider.products).thenReturn(UnmodifiableListView<Product>([]));
    when(
      mockShoppingOrchestrator.onStateChanged,
    ).thenAnswer((_) => orchestratorStreamController.stream);

    when(mockShoppingOrchestrator.currentState).thenReturn(ShoppingState());
    when(mockLocationService.needsPowerManagerPrompt).thenReturn(false);
    when(mockLocationService.userLocation).thenReturn(null);
  });

  tearDown(() {
    orchestratorStreamController.close();
  });

  // Helper function to build the HomeScreen with all necessary providers.
  Widget createHomeScreen() {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider<ProductProvider>.value(value: mockProductProvider),
        Provider<ShoppingOrchestrator>.value(value: mockShoppingOrchestrator),
        ChangeNotifierProvider<LocationService>.value(value: mockLocationService),
        ChangeNotifierProvider<SessionService>.value(value: sessionService),
        ChangeNotifierProvider<GuestService>.value(value: guestService),
        ChangeNotifierProvider<SettingsService>.value(value: settingsService),
      ],
      child: const MaterialApp(home: HomeScreen()),
    );
  }

  Future<void> logIn() async {
    await SessionStore().save(
      Session(email: 'ana@example.com', token: 't', expiresAt: DateTime.utc(2100)),
    );
    await sessionService.initialize();
  }

  testWidgets('should show loading indicator when provider is not initialized', (
    WidgetTester tester,
  ) async {
    // ARRANGE
    when(mockProductProvider.isInitialized).thenReturn(false);

    // ACT
    await tester.pumpWidget(createHomeScreen());

    // ASSERT
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
  });

  testWidgets('should display empty message when list is empty', (WidgetTester tester) async {
    // ARRANGE (default setup is empty list)

    // ACT
    await tester.pumpWidget(createHomeScreen());

    // ASSERT
    expect(find.text('Lista ta de cumpărături este goală.'), findsOneWidget);
  });

  testWidgets('should display a list of products when products exist', (WidgetTester tester) async {
    // ARRANGE
    final products = [Product(id: 1, name: 'Test Product')];
    when(mockProductProvider.products).thenReturn(UnmodifiableListView(products));

    // ACT
    await tester.pumpWidget(createHomeScreen());

    // ASSERT
    expect(find.byType(ListView), findsOneWidget);
    expect(find.text('Test Product'), findsOneWidget);
  });

  testWidgets('tapping the add button should add directly when the category is already known', (
    WidgetTester tester,
  ) async {
    // ARRANGE
    const productName = 'New Item';
    when(mockProductProvider.lookupCategory(productName)).thenAnswer((_) async => food);
    when(mockProductProvider.addProduct(any)).thenAnswer((_) async {});
    await tester.pumpWidget(createHomeScreen());

    // ACT
    await tester.enterText(find.byType(TextField), productName);
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();

    // ASSERT
    verify(mockProductProvider.addProduct(productName)).called(1);
    expect(find.byType(CategoryPickerScreen), findsNothing);
  });

  testWidgets('tapping the add button should show a category picker when the category is unknown, '
      'and adding with the chosen category after selection', (WidgetTester tester) async {
    // ARRANGE
    const productName = 'Unobtainium';
    final options = [
      const CategoryOption(id: 'ha', name: 'Bricolaj'),
      const CategoryOption(id: 'fb', name: 'Alimentar'),
    ];
    when(
      mockProductProvider.lookupCategory(productName),
    ).thenAnswer((_) async => const ProductCategory.missing());
    when(mockProductProvider.searchCategories(any)).thenAnswer((_) async => []);
    when(mockProductProvider.getMainCategories()).thenAnswer((_) async => options);
    when(mockProductProvider.addProductWithCategory(any, any)).thenAnswer((_) async {});
    await tester.pumpWidget(createHomeScreen());

    // ACT
    await tester.enterText(find.byType(TextField), productName);
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();

    // ASSERT: the picker is showing with both options.
    expect(find.byType(CategoryPickerScreen), findsOneWidget);
    expect(find.text('Bricolaj'), findsOneWidget);
    expect(find.text('Alimentar'), findsOneWidget);

    // ACT: pick one.
    await tester.tap(find.text('Bricolaj'));
    await tester.pumpAndSettle();

    // ASSERT
    verify(mockProductProvider.addProductWithCategory(productName, 'ha')).called(1);
    verifyNever(mockProductProvider.addProduct(any));
  });

  testWidgets('the stock is shown under the product, with the distance', (tester) async {
    const corner = TargetShop(shopId: 'store:7', name: 'Colț', latitude: 44.6, longitude: 26.07);
    when(mockLocationService.userLocation).thenReturn(
      const AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: false),
    );
    when(mockProductProvider.products).thenReturn(
      UnmodifiableListView([
        Product(id: 1, name: 'lapte'),
        Product(id: 2, name: 'unt', targetShop: corner),
        Product(id: 3, name: 'cafea'),
      ]),
    );
    when(mockShoppingOrchestrator.currentState).thenReturn(
      ShoppingState(
        productCategories: const {'lapte': food, 'unt': food, 'cafea': food},
        shopLocations: [
          ShopLocation(
            name: 'Prima',
            latitude: 44.4518,
            longitude: 26.07,
            products: ['lapte', 'cafea'],
            availability: const {'lapte': StockState.inStock},
          ),
          ShopLocation(
            shopId: 'store:7',
            name: 'Colț',
            latitude: 44.6,
            longitude: 26.07,
            products: ['unt'],
            targetProducts: ['unt'],
            availability: const {'unt': StockState.oldStock},
          ),
        ],
      ),
    );
    await tester.pumpWidget(createHomeScreen());

    Text? subtitleOf(String product) =>
        tester.widget<ListTile>(find.widgetWithText(ListTile, product)).subtitle as Text?;
    expect(subtitleOf('lapte')?.data, 'În stoc la Prima · 200 m');
    expect(subtitleOf('unt')?.data, 'Stoc vechi');
    expect(subtitleOf('cafea'), isNull);
  });

  testWidgets('asks which shop to show, and the answer can be changed later', (tester) async {
    await settingsService.initialize();
    await tester.pumpWidget(createHomeScreen());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Cu produsul în stoc'));
    await tester.pumpAndSettle();
    expect(settingsService.shopPreference, ShopPreference.inStock);

    await tester.tap(find.byTooltip('Setări'));
    await tester.pumpAndSettle();
    expect(find.text('Ce magazin îți arătăm?'), findsOneWidget);
    await tester.tap(find.text('Cel mai apropiat'));
    await tester.pumpAndSettle();

    expect(settingsService.shopPreference, ShopPreference.closest);
    final radio = tester.widget<RadioGroup<ShopPreference>>(
      find.byType(RadioGroup<ShopPreference>),
    );
    expect(radio.groupValue, ShopPreference.closest);
  });

  testWidgets('the name of the app is whole on a narrow screen', (tester) async {
    tester.view
      ..physicalSize = const Size(320, 640)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(createHomeScreen());

    final title = tester.renderObject<RenderParagraph>(find.text('BuyBeacon'));
    expect(
      title.size.width,
      greaterThanOrEqualTo(title.getMaxIntrinsicWidth(double.infinity)),
    );
  });

  testWidgets('coming back to the app reads the list, then the stock', (tester) async {
    when(mockProductProvider.refresh()).thenAnswer((_) async {});
    when(
      mockShoppingOrchestrator.refreshStock(onlyIfOld: true),
    ).thenAnswer((_) async => StockRefresh.failed);
    await tester.pumpWidget(createHomeScreen());

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();

    verifyInOrder([
      mockProductProvider.refresh(),
      mockShoppingOrchestrator.refreshStock(onlyIfOld: true),
    ]);
    expect(find.textContaining('Stocul nu a putut fi actualizat.'), findsOneWidget);
    expect(find.byTooltip('Actualizează stocul'), findsOneWidget);
  });

  testWidgets('an error that came while another screen was open is not shown later', (
    tester,
  ) async {
    await tester.pumpWidget(createHomeScreen());
    final navigator = tester.state<NavigatorState>(find.byType(Navigator));
    navigator.push(
      MaterialPageRoute<void>(builder: (_) => const Scaffold(body: Text('Harta'))),
    );
    await tester.pumpAndSettle();
    orchestratorStreamController.add(ShoppingState(hasConnectionError: true));
    await tester.pumpAndSettle();

    navigator.pop();
    await tester.pumpAndSettle();

    final message = find.textContaining('Magazinele nu au putut fi actualizate.');
    expect(message, findsNothing);
    orchestratorStreamController.add(ShoppingState(hasConnectionError: true));
    await tester.pumpAndSettle();
    expect(message, findsOneWidget);
  });

  testWidgets('a failed refresh at resume is shown on the screen in front', (tester) async {
    when(mockProductProvider.refresh()).thenAnswer((_) async {});
    when(
      mockShoppingOrchestrator.refreshStock(onlyIfOld: true),
    ).thenAnswer((_) async => StockRefresh.failed);
    await tester.pumpWidget(createHomeScreen());
    final navigator = tester.state<NavigatorState>(find.byType(Navigator));
    navigator.push(
      MaterialPageRoute<void>(builder: (_) => const Scaffold(body: Text('Harta'))),
    );
    await tester.pumpAndSettle();

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();

    final message = find.textContaining('Stocul nu a putut fi actualizat.');
    expect(message.hitTestable(), findsOneWidget);
    await tester.pumpAndSettle(const Duration(seconds: 5));
    navigator.pop();
    await tester.pumpAndSettle();
    expect(message, findsNothing);
  });

  testWidgets('a product without a category asks for one, the others do not', (tester) async {
    when(mockProductProvider.products).thenReturn(
      UnmodifiableListView([Product(id: 1, name: 'caiet'), Product(id: 2, name: 'cafea')]),
    );
    when(mockShoppingOrchestrator.currentState).thenReturn(
      ShoppingState(productCategories: const {'caiet': ProductCategory.missing(), 'cafea': food}),
    );
    when(mockProductProvider.searchCategories('caiet')).thenAnswer(
      (_) async => [const CategoryOption(id: 'os-4', name: 'Caiete', parentName: 'Papetărie')],
    );
    when(mockProductProvider.getMainCategories()).thenAnswer((_) async => []);
    when(mockProductProvider.chooseCategory(any, any)).thenAnswer((_) async {});
    await tester.pumpWidget(createHomeScreen());

    await tester.tap(find.text('Alege categoria ca să căutăm magazine'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Caiete'));
    await tester.pumpAndSettle();

    verify(mockProductProvider.chooseCategory('caiet', 'os-4')).called(1);
    expect(find.text('Categoria a fost salvată.'), findsOneWidget);
  });

  testWidgets('a signed-in user can replace an existing product category', (tester) async {
    await logIn();
    when(mockProductProvider.products).thenReturn(
      UnmodifiableListView([Product(id: 1, name: 'cafea')]),
    );
    when(mockShoppingOrchestrator.currentState).thenReturn(
      ShoppingState(productCategories: const {'cafea': food}),
    );
    when(mockProductProvider.searchCategories('cafea')).thenAnswer(
      (_) async => const [
        CategoryOption(id: 'fb-1-3', name: 'Cafea'),
        CategoryOption(id: 'fb-2-1-3', name: 'Pâine'),
      ],
    );
    when(mockProductProvider.getMainCategories()).thenAnswer((_) async => []);
    when(mockProductProvider.chooseCategory(any, any)).thenAnswer((_) async {});
    await tester.pumpWidget(createHomeScreen());

    await tester.tap(find.byTooltip('Schimbă categoria'));
    await tester.pumpAndSettle();
    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Cafea')).selected, isTrue);
    await tester.tap(find.text('Pâine'));
    await tester.pumpAndSettle();

    verify(mockProductProvider.chooseCategory('cafea', 'fb-2-1-3')).called(1);
    expect(find.text('Categoria a fost salvată.'), findsOneWidget);
  });

  group('choosing a shop', () {
    const mega = TargetShop(
      shopId: 'osm:node:1',
      name: 'Mega Image',
      latitude: 44.5,
      longitude: 26.2,
    );

    const lidl = StoreChain(id: 'lidl', name: 'Lidl');

    Future<void> open(WidgetTester tester, {TargetShop? target, StoreChain? chain}) async {
      when(mockProductProvider.products).thenReturn(
        UnmodifiableListView([
          Product(id: 4, name: 'cafea', targetShop: target, targetChain: chain),
        ]),
      );
      when(mockProductProvider.moveProducts(any, any)).thenAnswer((_) async {});
      when(mockProductProvider.getChains()).thenAnswer(
        (_) async => const [
          StoreChain(id: 'la-doi-pasi', name: 'La Doi Pași'),
          lidl,
          StoreChain(id: 'penny', name: 'Penny'),
        ],
      );
      when(mockShoppingOrchestrator.knownShops()).thenAnswer(
        (_) async => [
          (
            shop: ShopLocation(
              shopId: 'place:ChIJpenny',
              name: 'Penny',
              latitude: 1,
              longitude: 1,
              products: ['cafea'],
              source: 'google_places',
            ),
            distance: 90.0,
          ),
          (
            shop: ShopLocation(
              shopId: 'osm:way:2',
              name: 'Froo',
              latitude: 1,
              longitude: 1,
              products: ['cafea'],
              source: 'openstreetmap',
            ),
            distance: 350.0,
          ),
        ],
      );
      await tester.pumpWidget(createHomeScreen());
      await tester.tap(find.byTooltip('Alege magazinul'));
      await tester.pumpAndSettle();
    }

    StoreChoice chosen() {
      final call = verify(mockProductProvider.moveProducts(captureAny, captureAny))..called(1);
      expect((call.captured.first as List<Product>).single.id, 4);
      return call.captured.last as StoreChoice;
    }

    testWidgets('offers map search instead of chain choices', (tester) async {
      await logIn();
      await open(tester);
      await tester.enterText(find.byType(TextField), 'penny');
      await tester.pumpAndSettle();
      expect(find.text('Penny'), findsOneWidget);
      expect(find.text('Orice Penny'), findsNothing);
      expect(find.text('În apropiere · 10 km'), findsOneWidget);
      expect(find.text('Caută „penny” pe hartă'), findsOneWidget);
      verifyNever(mockProductProvider.getChains());
    });

    testWidgets('a legacy chain can be removed but cannot be chosen again', (tester) async {
      await logIn();
      await open(tester, chain: lidl);

      expect(find.text('Orice Lidl'), findsNothing);
      await tester.tap(find.text('Orice magazin'));
      await tester.pumpAndSettle();

      expect(chosen(), const StoreChoice.anywhere());
      expect(find.text('Orice Lidl'), findsOneWidget);
      expect(find.text('Căutăm din nou în toate magazinele.'), findsOneWidget);
    });

    testWidgets('a shop can replace the chosen chain', (tester) async {
      await logIn();
      await open(tester, chain: lidl);

      await tester.tap(find.text('Froo'));
      await tester.pumpAndSettle();

      expect(chosen(), const StoreChoice.shop('osm:way:2', 'Froo'));
    });

    testWidgets('city search explains the radius and hides local suggestions', (tester) async {
      await logIn();
      await open(tester);
      await tester.enterText(find.byType(TextField), 'Penny');
      await tester.tap(find.text('În apropiere · 10 km'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Oraș și împrejurimi').last);
      await tester.pumpAndSettle();
      expect(find.text('Numele orașului'), findsOneWidget);
      expect(find.text('Din centru până la cel mai îndepărtat punct al graniței'), findsOneWidget);
      expect(find.text('Penny'), findsOneWidget);
      expect(find.text('Magazine apropiate'), findsNothing);
      await tester.tap(find.byTooltip('Caută magazinul'));
      await tester.pumpAndSettle();
      expect(find.textContaining('cel puțin două'), findsOneWidget);
    });

    testWidgets('rejects short queries before searching', (tester) async {
      await logIn();
      await open(tester);
      await tester.enterText(find.byType(TextField), 'x');
      await tester.tap(find.byTooltip('Caută magazinul'));
      await tester.pumpAndSettle();
      expect(find.textContaining('cel puțin două'), findsOneWidget);
    });

    testWidgets('needs an account', (tester) async {
      await open(tester);

      expect(find.text('Conectează-te ca să alegi un magazin pentru un produs.'), findsOneWidget);
      expect(find.byType(TargetShopScreen), findsNothing);
    });

    testWidgets('offers shops from both sources and saves the choice', (tester) async {
      await logIn();
      await open(tester);

      expect(find.text('La 0,35 km'), findsOneWidget);
      expect(find.text('Date magazine: © OpenStreetMap contributors, Google Maps'), findsOneWidget);
      await tester.tap(find.text('Penny'));
      await tester.pumpAndSettle();

      expect(chosen(), const StoreChoice.shop('place:ChIJpenny', 'Penny'));
      expect(find.text('Magazinul a fost ales.'), findsOneWidget);
    });

    testWidgets('shows the chosen shop and lets it be removed', (tester) async {
      await logIn();
      await open(tester, target: mega);

      expect(find.text('Magazinul ales acum'), findsOneWidget);
      await tester.tap(find.text('Orice magazin'));
      await tester.pumpAndSettle();

      expect(chosen(), const StoreChoice.anywhere());
      expect(find.text('Mega Image'), findsOneWidget);
    });

    testWidgets('keeping the same shop or going back saves nothing', (tester) async {
      await logIn();
      await open(tester, target: mega);
      await tester.tap(find.text('Mega Image'));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('Alege magazinul'));
      await tester.pumpAndSettle();
      await tester.pageBack();
      await tester.pumpAndSettle();

      verifyNever(mockProductProvider.moveProducts(any, any));
    });

    testWidgets('a failed search can be tried again', (tester) async {
      await logIn();
      await open(tester, target: mega);
      await tester.pageBack();
      await tester.pumpAndSettle();
      when(
        mockShoppingOrchestrator.knownShops(),
      ).thenAnswer((_) async => throw const SocketException('x'));
      await tester.tap(find.byTooltip('Alege magazinul'));
      await tester.pumpAndSettle();

      expect(find.textContaining('Verifică internetul'), findsOneWidget);
      when(mockShoppingOrchestrator.knownShops()).thenAnswer((_) async => []);
      await tester.tap(find.text('Reîncearcă'));
      await tester.pumpAndSettle();

      expect(find.text('Caută un magazin după nume pentru a-l vedea pe hartă.'), findsOneWidget);
    });
  });

  group('list grouped by store', () {
    const lidl = StoreChain(id: 'lidl', name: 'Lidl');
    const penny = TargetShop(shopId: 'osm:way:7', name: 'Penny', latitude: 44.5, longitude: 26.2);
    const pennyChoice = StoreChoice.shop('osm:way:7', 'Penny');
    final products = [
      Product(id: 1, name: 'cuie'),
      Product(id: 2, name: 'cheddar', targetChain: lidl),
      Product(id: 3, name: 'castraveti', targetShop: penny),
      Product(id: 4, name: 'unt', targetChain: lidl),
    ];

    Future<void> open(WidgetTester tester, [List<Product>? shown]) async {
      when(mockProductProvider.products).thenReturn(UnmodifiableListView(shown ?? products));
      when(mockProductProvider.lookupCategory(any)).thenAnswer((_) async => food);
      when(mockProductProvider.addProduct(any, store: anyNamed('store'))).thenAnswer((_) async {});
      when(mockProductProvider.moveProducts(any, any)).thenAnswer((_) async {});
      when(mockProductProvider.getChains()).thenAnswer((_) async => const [lidl]);
      when(mockShoppingOrchestrator.knownShops()).thenAnswer((_) async => []);
      await logIn();
      await tester.pumpWidget(createHomeScreen());
      await tester.pump();
    }

    Future<void> addInDialog(WidgetTester tester, String name) async {
      final dialog = find.byType(AlertDialog);
      await tester.enterText(find.descendant(of: dialog, matching: find.byType(TextField)), name);
      await tester.tap(find.text('Adaugă'));
      await tester.pumpAndSettle();
    }

    testWidgets('stores come first, products without a store last', (tester) async {
      await open(tester);

      double top(String text) => tester.getTopLeft(find.text(text)).dy;
      final order = ['Orice Lidl', 'cheddar', 'unt', 'Penny', 'castraveti', 'Oriunde', 'cuie'];
      final sorted = [...order]..sort((a, b) => top(a).compareTo(top(b)));
      expect(sorted, order);
    });

    testWidgets('a list without stores has no headers', (tester) async {
      await open(tester, [products.first]);

      expect(find.text('cuie'), findsOneWidget);
      expect(find.text('Oriunde'), findsNothing);
    });

    testWidgets('a product is added straight to a store', (tester) async {
      await open(tester);

      expect(find.byTooltip('Adaugă la Orice Lidl'), findsNothing);
      await tester.tap(find.byTooltip('Adaugă la Penny'));
      await tester.pumpAndSettle();
      await addInDialog(tester, 'lapte');

      verify(mockProductProvider.addProduct('lapte', store: pennyChoice)).called(1);
      expect(find.byType(AlertDialog), findsNothing);
      expect(find.text('Produsul a fost adăugat.'), findsOneWidget);
    });

    testWidgets('a refused product keeps the dialog open with the reason', (tester) async {
      await open(tester);
      when(
        mockProductProvider.addProduct(any, store: anyNamed('store')),
      ).thenAnswer((_) async => throw ApiException('x', code: ApiException.productAlreadyInList));

      await tester.tap(find.byTooltip('Adaugă la Penny'));
      await tester.pumpAndSettle();
      await addInDialog(tester, 'unt');

      expect(find.byType(AlertDialog), findsOneWidget);
      expect(find.text('Produsul este deja în listă.'), findsOneWidget);
    });

    testWidgets('a product that did not reach its store is explained', (tester) async {
      await open(tester);
      when(mockProductProvider.addProduct(any, store: anyNamed('store'))).thenAnswer(
        (_) async => throw const ProductAddedWithoutStoreException(SocketException('x')),
      );

      await tester.tap(find.byTooltip('Adaugă la Penny'));
      await tester.pumpAndSettle();
      await addInDialog(tester, 'lapte');

      expect(find.byType(AlertDialog), findsNothing);
      expect(find.textContaining('adăugat la „Oriunde”'), findsOneWidget);
    });

    testWidgets('the typed product can be added to a listed shop', (tester) async {
      await open(tester, [products[2]]);
      await tester.enterText(find.byType(TextField), 'lapte');

      await tester.tap(find.byTooltip('Adaugă la un magazin'));
      await tester.pumpAndSettle();
      expect(find.text('Orice magazin'), findsNothing);
      await tester.tap(find.text('Penny'));
      await tester.pumpAndSettle();

      verify(mockProductProvider.addProduct('lapte', store: pennyChoice)).called(1);
    });

    testWidgets('without a typed product its name is asked after the store', (tester) async {
      await open(tester, [products[2]]);

      await tester.tap(find.byTooltip('Adaugă la un magazin'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Penny'));
      await tester.pumpAndSettle();
      await addInDialog(tester, 'lapte');

      verify(mockProductProvider.addProduct('lapte', store: pennyChoice)).called(1);
    });

    testWidgets('selected products are moved together', (tester) async {
      await open(tester);

      await tester.longPress(find.text('cuie'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('cheddar'));
      await tester.pumpAndSettle();
      expect(find.text('Selectate: 2'), findsOneWidget);

      await tester.tap(find.byTooltip('Mută la un magazin'));
      await tester.pumpAndSettle();
      expect(find.text('Magazin pentru 2 produse'), findsOneWidget);
      await tester.tap(find.text('Penny'));
      await tester.pumpAndSettle();

      final moved =
          verify(
                mockProductProvider.moveProducts(
                  captureAny,
                  const StoreChoice.shop('osm:way:7', 'Penny'),
                ),
              ).captured.single
              as List<Product>;
      expect(moved.map((product) => product.name), ['cuie', 'cheddar']);
      expect(find.text('BuyBeacon'), findsOneWidget);
    });

    testWidgets('an interrupted move says how many were moved', (tester) async {
      await open(tester);
      when(mockProductProvider.moveProducts(any, any)).thenAnswer(
        (_) async => throw const ProductsPartlyMovedException(1, 2, SocketException('x')),
      );

      await tester.longPress(find.text('cuie'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('castraveti'));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('Mută la un magazin'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Penny'));
      await tester.pumpAndSettle();

      expect(find.textContaining('Mutate: 1 din 2.'), findsOneWidget);
    });

    testWidgets('the back button ends the selection, not the app', (tester) async {
      await open(tester);
      await tester.longPress(find.text('cuie'));
      await tester.pumpAndSettle();

      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();

      expect(find.text('BuyBeacon'), findsOneWidget);
      expect(find.text('cuie'), findsOneWidget);
    });

    testWidgets('a guest cannot select or add to a store', (tester) async {
      when(mockProductProvider.products).thenReturn(UnmodifiableListView([products.first]));
      await tester.pumpWidget(createHomeScreen());

      expect(find.byTooltip('Adaugă la un magazin'), findsNothing);
      await tester.longPress(find.text('cuie'));
      await tester.pumpAndSettle();

      expect(find.text('BuyBeacon'), findsOneWidget);
      expect(find.textContaining('Conectează-te'), findsOneWidget);
    });
  });

  testWidgets('tapping the delete icon should call deleteProduct on the provider', (
    WidgetTester tester,
  ) async {
    // ARRANGE
    final productToDelete = Product(id: 5, name: 'Item to delete');
    when(mockProductProvider.products).thenReturn(UnmodifiableListView([productToDelete]));
    when(mockProductProvider.deleteProduct(any)).thenAnswer((_) async {});
    await tester.pumpWidget(createHomeScreen());

    // ACT
    await tester.tap(find.byIcon(Icons.delete_outline));
    await tester.pump();

    // ASSERT
    verify(mockProductProvider.deleteProduct(5)).called(1);
  });

  testWidgets('shows the power manager banner when the OEM health check flags it', (
    WidgetTester tester,
  ) async {
    // ARRANGE
    when(mockLocationService.needsPowerManagerPrompt).thenReturn(true);

    // ACT
    await tester.pumpWidget(createHomeScreen());

    // ASSERT
    expect(find.byType(MaterialBanner), findsOneWidget);
    expect(find.text('Deschide setările'), findsOneWidget);
  });

  testWidgets('dismissing the power manager banner hides it', (WidgetTester tester) async {
    // ARRANGE
    when(mockLocationService.needsPowerManagerPrompt).thenReturn(true);
    await tester.pumpWidget(createHomeScreen());
    expect(find.byType(MaterialBanner), findsOneWidget);

    // ACT
    await tester.tap(find.text('Închide'));
    await tester.pump();

    // ASSERT
    expect(find.byType(MaterialBanner), findsNothing);
  });

  testWidgets('does not show the power manager banner when not flagged', (
    WidgetTester tester,
  ) async {
    // ACT
    await tester.pumpWidget(createHomeScreen());

    // ASSERT
    expect(find.byType(MaterialBanner), findsNothing);
  });

  group('messages', () {
    Future<void> add(WidgetTester tester, String name) async {
      await tester.pumpWidget(createHomeScreen());
      await tester.enterText(find.byType(TextField), name);
      await tester.tap(find.byIcon(Icons.add));
      await tester.pumpAndSettle();
    }

    String typed(WidgetTester tester) {
      return tester.widget<TextField>(find.byType(TextField)).controller!.text;
    }

    testWidgets('an added product is confirmed and the field is emptied', (tester) async {
      when(mockProductProvider.lookupCategory(any)).thenAnswer((_) async => food);
      when(mockProductProvider.addProduct(any)).thenAnswer((_) async {});

      await add(tester, 'lapte');

      expect(find.text('Produsul a fost adăugat.'), findsOneWidget);
      expect(typed(tester), isEmpty);
    });

    testWidgets('a refused product shows the reason and stays in the field', (tester) async {
      when(mockProductProvider.lookupCategory(any)).thenAnswer((_) async => food);
      when(
        mockProductProvider.addProduct(any),
      ).thenAnswer((_) async => throw ApiException('x', code: ApiException.productAlreadyInList));

      await add(tester, 'lapte');

      expect(find.text('Produsul este deja în listă.'), findsOneWidget);
      expect(typed(tester), 'lapte');
    });

    testWidgets('adding without internet names the problem', (tester) async {
      when(
        mockProductProvider.lookupCategory(any),
      ).thenAnswer((_) async => throw const SocketException('x'));

      await add(tester, 'lapte');

      expect(find.textContaining('Verifică internetul'), findsOneWidget);
      expect(typed(tester), 'lapte');
    });

    testWidgets('closing the category picker adds nothing and shows nothing', (tester) async {
      when(
        mockProductProvider.lookupCategory(any),
      ).thenAnswer((_) async => const ProductCategory.missing());
      when(mockProductProvider.searchCategories(any)).thenAnswer((_) async => []);
      when(mockProductProvider.getMainCategories()).thenAnswer((_) async => []);

      await add(tester, 'lapte');
      await tester.pageBack();
      await tester.pumpAndSettle();

      expect(find.byType(SnackBar), findsNothing);
      verifyNever(mockProductProvider.addProductWithCategory(any, any));
      expect(typed(tester), 'lapte');
    });

    testWidgets('a second tap does not add twice', (tester) async {
      final lookup = Completer<ProductCategory>();
      when(mockProductProvider.lookupCategory(any)).thenAnswer((_) => lookup.future);
      when(mockProductProvider.addProduct(any)).thenAnswer((_) async {});
      await tester.pumpWidget(createHomeScreen());
      await tester.enterText(find.byType(TextField), 'lapte');

      await tester.tap(find.byIcon(Icons.add));
      await tester.pump();
      await tester.tap(find.byIcon(Icons.add));
      lookup.complete(food);
      await tester.pumpAndSettle();

      verify(mockProductProvider.addProduct('lapte')).called(1);
    });

    testWidgets('deleting is confirmed, or the reason is shown', (tester) async {
      when(
        mockProductProvider.products,
      ).thenReturn(UnmodifiableListView([Product(id: 5, name: 'lapte')]));
      when(mockProductProvider.deleteProduct(5)).thenAnswer((_) async {});
      await tester.pumpWidget(createHomeScreen());

      await tester.tap(find.byIcon(Icons.delete_outline));
      await tester.pumpAndSettle();
      expect(find.text('Produsul a fost șters.'), findsOneWidget);

      when(
        mockProductProvider.deleteProduct(5),
      ).thenAnswer((_) async => throw const SocketException('x'));
      await tester.tap(find.byIcon(Icons.delete_outline));
      await tester.pumpAndSettle();
      expect(find.textContaining('Verifică internetul'), findsOneWidget);
    });
  });

  group('phone products after login', () {
    Future<void> ask(WidgetTester tester, int count) async {
      var movable = count;
      when(mockProductProvider.movableGuestProducts).thenAnswer((_) => movable);
      when(mockProductProvider.keepGuestProductsOnPhone()).thenAnswer((_) => movable = 0);
      await tester.pumpWidget(createHomeScreen());
      await tester.pumpAndSettle();
    }

    void answerMove(Future<List<ApiException>> Function() answer) {
      when(mockProductProvider.moveGuestProducts()).thenAnswer((_) {
        when(mockProductProvider.movableGuestProducts).thenReturn(0);
        return answer();
      });
    }

    testWidgets('are moved when the user agrees', (tester) async {
      answerMove(() async => []);
      await ask(tester, 5);
      expect(find.text('Muți în cont cele 5 produse de pe telefon?'), findsOneWidget);

      await tester.tap(find.text('Da'));
      await tester.pumpAndSettle();

      expect(find.text('Produsele au fost mutate în cont.'), findsOneWidget);
      expect(find.byType(AlertDialog), findsNothing);
    });

    testWidgets('stay on the phone when the user refuses', (tester) async {
      await ask(tester, 1);
      expect(find.text('Muți în cont produsul de pe telefon?'), findsOneWidget);

      await tester.tap(find.text('Nu'));
      await tester.pumpAndSettle();

      verify(mockProductProvider.keepGuestProductsOnPhone()).called(1);
      verifyNever(mockProductProvider.moveGuestProducts());
      expect(find.byType(AlertDialog), findsNothing);
    });

    testWidgets('that did not fit are counted', (tester) async {
      final refusal = ApiException('x', code: 'PRODUCT_LIMIT_EXCEEDED');
      answerMove(() async => [refusal, refusal]);
      await ask(tester, 20);
      expect(find.text('Muți în cont cele 20 de produse de pe telefon?'), findsOneWidget);

      await tester.tap(find.text('Da'));
      await tester.pumpAndSettle();

      expect(find.text('Ai atins numărul maxim de produse. Rămase pe telefon: 2.'), findsOneWidget);
    });

    testWidgets('a failed move shows the reason', (tester) async {
      answerMove(() async => throw const SocketException('x'));
      await ask(tester, 2);

      await tester.tap(find.text('Da'));
      await tester.pumpAndSettle();

      expect(find.textContaining('Nu toate produsele au fost mutate.'), findsOneWidget);
    });

    testWidgets('are not asked about over another screen', (tester) async {
      await tester.pumpWidget(createHomeScreen());
      final navigator = tester.state<NavigatorState>(find.byType(Navigator));
      navigator.push(MaterialPageRoute<void>(builder: (_) => const Text('Conectare')));
      await tester.pumpAndSettle();

      when(mockProductProvider.movableGuestProducts).thenReturn(3);
      await tester.pumpAndSettle();
      expect(find.byType(AlertDialog), findsNothing);

      navigator.pop();
      await tester.pumpAndSettle();
      expect(find.byType(AlertDialog), findsOneWidget);
    });
  });

  group('guest limit', () {
    void showProducts(int count) {
      when(mockProductProvider.products).thenReturn(
        UnmodifiableListView([for (var i = 1; i <= count; i++) Product(id: i, name: 'p$i')]),
      );
    }

    testWidgets('a product over the limit offers the login screen', (tester) async {
      when(
        mockProductProvider.lookupCategory(any),
      ).thenAnswer((_) async => throw const GuestLimitException(3));
      await tester.pumpWidget(createHomeScreen());
      await tester.enterText(find.byType(TextField), 'lapte');
      await tester.tap(find.byIcon(Icons.add));
      await tester.pumpAndSettle();

      expect(
        find.text('Fără cont poți avea cel mult 3 produse. Conectează-te ca să adaugi mai multe.'),
        findsOneWidget,
      );
      await tester.tap(find.text('Conectare'));
      await tester.pumpAndSettle();
      expect(find.text('Continuă fără cont'), findsOneWidget);
    });

    testWidgets('a longer list explains which products are searched', (tester) async {
      await guestService.initialize();
      showProducts(4);
      await tester.pumpWidget(createHomeScreen());

      expect(find.textContaining('doar pentru primele 3 din listă'), findsOneWidget);
      expect(find.text('p4'), findsOneWidget);
    });

    testWidgets('nothing is shown within the limit or before it is known', (tester) async {
      showProducts(4);
      await tester.pumpWidget(createHomeScreen());
      expect(find.textContaining('Fără cont'), findsNothing);

      showProducts(3);
      await guestService.initialize();
      await tester.pumpAndSettle();
      expect(find.textContaining('Fără cont'), findsNothing);
    });
  });

  group('stop button', () {
    final List<MethodCall> platformCalls = [];

    setUp(() {
      platformCalls.clear();
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        (call) async {
          platformCalls.add(call);
          return null;
        },
      );
      when(mockShoppingOrchestrator.shutdown()).thenAnswer((_) async {});
    });

    tearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        null,
      );
    });

    bool closedApp() => platformCalls.any((call) => call.method == 'SystemNavigator.pop');

    testWidgets('sits to the right of the map button', (WidgetTester tester) async {
      await tester.pumpWidget(createHomeScreen());

      final mapX = tester.getCenter(find.byIcon(Icons.map)).dx;
      final stopX = tester.getCenter(find.byIcon(Icons.power_settings_new)).dx;
      expect(stopX, greaterThan(mapX));
    });

    testWidgets('cancelling the dialog keeps the app running', (WidgetTester tester) async {
      await tester.pumpWidget(createHomeScreen());

      await tester.tap(find.byIcon(Icons.power_settings_new));
      await tester.pumpAndSettle();
      expect(find.text('Oprești BuyBeacon?'), findsOneWidget);

      await tester.tap(find.text('Anulează'));
      await tester.pumpAndSettle();

      expect(find.text('Oprești BuyBeacon?'), findsNothing);
      verifyNever(mockShoppingOrchestrator.shutdown());
      expect(closedApp(), isFalse);
    });

    testWidgets('confirming shuts everything down, then closes the app', (
      WidgetTester tester,
    ) async {
      await tester.pumpWidget(createHomeScreen());

      await tester.tap(find.byIcon(Icons.power_settings_new));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Oprește'));
      await tester.pumpAndSettle();

      verify(mockShoppingOrchestrator.shutdown()).called(1);
      expect(closedApp(), isTrue);
    });
  });
}
