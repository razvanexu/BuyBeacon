import 'dart:async';
import 'dart:collection';
import 'dart:developer';

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/location_unavailable_exception.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';

import 'shopping_orchestrator_test.mocks.dart';

@GenerateMocks([ProductRepository, GeofenceService, LocationService])
void main() {
  late ShoppingOrchestrator orchestrator;
  late MockProductRepository mockProductRepository;
  late MockGeofenceService mockGeofenceService;
  late MockLocationService mockLocationService;
  late CustomMockProductProvider customMockProductProvider;

  setUp(() {
    log('TEST_DEBUG: setUp START');
    mockProductRepository = MockProductRepository();
    log('TEST_DEBUG: setUp - mockProductRepository created');
    mockGeofenceService = MockGeofenceService();
    log('TEST_DEBUG: setUp - mockGeofenceService created');
    mockLocationService = MockLocationService();
    when(mockLocationService.userLocation).thenReturn(null);
    when(mockLocationService.getCurrentLocation()).thenAnswer(
      (_) async =>
          const AppLocation(latitude: 44.46, longitude: 26.07, accuracy: 5, isMoving: false),
    );
    log('TEST_DEBUG: setUp - mockLocationService created');
    customMockProductProvider = CustomMockProductProvider();
    log('TEST_DEBUG: setUp - customMockProductProvider created');

    when(
      mockProductRepository.getAllProducts(),
    ).thenAnswer((_) async => customMockProductProvider.productsInternal);
    log('TEST_DEBUG: setUp - getAllProducts STUBBED');
    when(
      mockProductRepository.findShopsForProducts(
        any,
        latitude: anyNamed('latitude'),
        longitude: anyNamed('longitude'),
      ),
    ).thenAnswer((_) async => []);
    log('TEST_DEBUG: setUp - findShopsForProducts STUBBED');
    when(
      mockProductRepository.findStock(
        any,
        latitude: anyNamed('latitude'),
        longitude: anyNamed('longitude'),
      ),
    ).thenAnswer((_) async => const StockAnswer());
    when(mockProductRepository.resolveCategories(any)).thenAnswer((_) async => {});
    when(mockGeofenceService.addGeofences(any)).thenAnswer((_) async {});
    log('TEST_DEBUG: setUp - addGeofences STUBBED');

    log('TEST_DEBUG: setUp - ABOUT TO CREATE ShoppingOrchestrator');
    orchestrator = ShoppingOrchestrator(
      editDelay: Duration.zero,
      productProvider: customMockProductProvider,
      productRepository: mockProductRepository,
      geofenceService: mockGeofenceService,
      locationService: mockLocationService,
    );
    log('TEST_DEBUG: setUp - ShoppingOrchestrator CREATED');
    log('TEST_DEBUG: setUp END');
  });

  tearDown(() {
    orchestrator.dispose();
  });

  group('list edits', () {
    setUp(() {
      orchestrator.dispose();
      orchestrator = ShoppingOrchestrator(
        productProvider: customMockProductProvider,
        productRepository: mockProductRepository,
        geofenceService: mockGeofenceService,
        locationService: mockLocationService,
      );
    });

    void change(List<String> names) {
      customMockProductProvider.productsInternal = names
          .map((name) => Product(name: name))
          .toList();
      customMockProductProvider.triggerOnProductsChanged();
    }

    test('only searches for the latest list after a quiet period', () {
      fakeAsync((async) {
        change(['milk']);
        async.elapse(const Duration(milliseconds: 400));
        change(['milk', 'bread']);
        async.elapse(const Duration(milliseconds: 599));
        verifyNever(mockProductRepository.resolveCategories(any));
        async.elapse(const Duration(milliseconds: 1));
        verify(mockProductRepository.resolveCategories(['milk', 'bread'])).called(1);
        verify(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).called(1);
      });
    });

    test('clearing cancels the queued search and removes geofences immediately', () {
      fakeAsync((async) {
        change(['milk']);
        change([]);
        async.flushMicrotasks();
        verify(mockGeofenceService.addGeofences([])).called(1);
        async.elapse(const Duration(seconds: 1));
        verify(mockProductRepository.resolveCategories(any)).called(1);
      });
    });

    test('dispose cancels pending edits', () {
      fakeAsync((async) {
        change(['milk']);
        orchestrator.dispose();
        async.elapse(const Duration(seconds: 1));
        verifyNever(mockProductRepository.resolveCategories(any));
      });
    });
  });

  group('Shopping Orchestrator', () {
    test('when products change should fetch shops and update geofences', () async {
      // ARRANGE
      final products = [Product(name: 'Test Product X')]; // Use a unique name for clarity
      final shopLocations = [
        ShopLocation(
          name: 'Test Shop X',
          latitude: 1.0,
          longitude: 1.0,
          products: products.map((p) => p.name).toList(),
        ),
      ];
      final customProductProvider = customMockProductProvider;
      customProductProvider.productsInternal = products; // So productProvider.products is correct

      // Stub for the call we are verifying (findShopsForProducts)
      when(
        mockProductRepository.findShopsForProducts(
          products,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) async {
        log('Test: mockProductRepository.findShopsForProducts() was called.', name: '[TestFlow]');
        return shopLocations;
      });
      // Stub for the geofence call
      when(mockGeofenceService.addGeofences(shopLocations)).thenAnswer((_) async {
        log('Test: mockGeofenceService.addGeofences() was called.', name: '[TestFlow]');
      });

      expectLater(
        orchestrator.onStateChanged,
        emitsInOrder([
          isA<ShoppingState>().having((s) => s.isLoading, 'isLoading', true),
          isA<ShoppingState>()
              .having((s) => s.isLoading, 'isLoading', false)
              .having((s) => s.shopLocations, 'shopLocations', shopLocations),
          // Expect specific locations
        ]),
      );

      // ACT
      log(
        'Test: Calling customProductProvider.triggerOnProductsChanged() to start the action.',
        name: '[TestFlow]',
      );
      customProductProvider.triggerOnProductsChanged(); // Directly trigger the listener

      // Wait for the expected calls to complete.
      // untilCalled is very helpful for debugging async mock interactions.

      await untilCalled(
        mockProductRepository.findShopsForProducts(
          products,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      );
      await untilCalled(mockGeofenceService.addGeofences(shopLocations));

      // ASSERT

      // This is line 74 in your original file structure:
      verify(
        mockProductRepository.findShopsForProducts(
          products,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).called(1);
      verify(mockGeofenceService.addGeofences(shopLocations)).called(1);
    });

    test('waits for a location, then searches at the first one', () async {
      const location = AppLocation(latitude: 44.5, longitude: 26.1, accuracy: 5, isMoving: true);
      when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);
      customMockProductProvider.productsInternal = [Product(name: 'paine')];

      customMockProductProvider.triggerOnProductsChanged();
      final waiting = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

      expect(waiting.hasConnectionError, isFalse);
      verifyNever(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      );

      when(mockLocationService.userLocation).thenReturn(location);
      when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => location);
      final onLocation =
          verify(mockLocationService.addListener(captureAny)).captured.single as void Function();
      onLocation();
      await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

      verify(
        mockProductRepository.findShopsForProducts(any, latitude: 44.5, longitude: 26.1),
      ).called(1);
    });

    test('adds the category of each product to the state', () async {
      customMockProductProvider.productsInternal = [
        Product(name: 'paine'),
        Product(name: 'baterie'),
      ];
      const categories = {
        'paine': ProductCategory(id: 'fb-2-1-3', shopGroup: 'fb-2-1'),
        'baterie': ProductCategory(id: 'el', shopGroup: 'el'),
      };
      when(
        mockProductRepository.resolveCategories(['paine', 'baterie']),
      ).thenAnswer((_) async => categories);

      customMockProductProvider.triggerOnProductsChanged();
      final state = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

      expect(state.productCategories, categories);
    });

    test('products without a category are not searched', () async {
      final bread = Product(name: 'paine');
      customMockProductProvider.productsInternal = [Product(name: 'caiet'), bread];
      when(mockProductRepository.resolveCategories(any)).thenAnswer(
        (_) async => const {
          'caiet': ProductCategory.missing(),
          'paine': ProductCategory(id: 'fb-2-1-3', shopGroup: 'fb-2-1'),
        },
      );

      customMockProductProvider.triggerOnProductsChanged();
      final state = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

      expect(state.needsCategory('caiet'), isTrue);
      expect(state.needsCategory('paine'), isFalse);
      verify(
        mockProductRepository.findShopsForProducts(
          [bread],
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).called(1);
    });

    test('a list without any category clears the shops and is not searched while moving', () async {
      customMockProductProvider.productsInternal = [Product(name: 'caiet')];
      when(
        mockProductRepository.resolveCategories(any),
      ).thenAnswer((_) async => const {'caiet': ProductCategory.missing()});

      customMockProductProvider.triggerOnProductsChanged();
      final state = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);
      when(
        mockLocationService.userLocation,
      ).thenReturn(const AppLocation(latitude: 44.5, longitude: 26.1, accuracy: 5, isMoving: true));
      final onLocation =
          verify(mockLocationService.addListener(captureAny)).captured.single as void Function();
      onLocation();

      expect(state.shopLocations, isEmpty);
      expect(orchestrator.currentState.isLoading, isFalse);
      verify(mockGeofenceService.addGeofences([])).called(1);
      verify(mockProductRepository.resolveCategories(any)).called(1);
    });

    test('a product whose lookup failed is still searched', () async {
      customMockProductProvider.productsInternal = [Product(name: 'paine')];

      customMockProductProvider.triggerOnProductsChanged();
      final state = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

      expect(state.needsCategory('paine'), isFalse);
      verify(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).called(1);
    });

    for (final failFirst in [false, true]) {
      test('serializes geofence updates and skips stale edits (failure: $failFirst)', () async {
        final first = Completer<void>();
        final applied = <List<String>>[];
        when(mockGeofenceService.addGeofences(any)).thenAnswer((call) async {
          final shops = call.positionalArguments.single as List<ShopLocation>;
          applied.add(shops.map((shop) => shop.name).toList());
          if (applied.length == 1) await first.future;
        });
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer(
          (_) async => [
            ShopLocation(name: 'Market', latitude: 44, longitude: 26, products: ['milk']),
          ],
        );
        for (final name in ['milk', 'bread', '']) {
          customMockProductProvider.productsInternal = name.isEmpty ? [] : [Product(name: name)];
          customMockProductProvider.triggerOnProductsChanged();
          await pumpEventQueue();
        }
        expect(applied, [
          ['Market'],
        ]);
        if (failFirst) {
          first.completeError(StateError('registration failed'));
        } else {
          first.complete();
        }
        await pumpEventQueue();
        expect(applied, [
          ['Market'],
          [],
        ]);
        expect(orchestrator.currentState.shopLocations, isEmpty);
        expect(orchestrator.currentState.isLoading, isFalse);
        expect(orchestrator.currentState.hasConnectionError, isFalse);
      });
    }

    test('a slow search does not replace the result of a newer one', () async {
      ShopLocation shop(String name) =>
          ShopLocation(name: name, latitude: 44.46, longitude: 26.07, products: ['paine']);
      final slow = Completer<List<ShopLocation>>();
      final answers = [
        slow.future,
        Future.value([shop('New')]),
      ];
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) => answers.removeAt(0));
      customMockProductProvider.productsInternal = [Product(name: 'paine')];

      customMockProductProvider.triggerOnProductsChanged();
      await pumpEventQueue();
      customMockProductProvider.triggerOnProductsChanged();
      await pumpEventQueue();
      slow.complete([shop('Old')]);
      await pumpEventQueue();

      expect(orchestrator.currentState.shopLocations.single.name, 'New');
      expect(orchestrator.currentState.isLoading, isFalse);
      verify(mockGeofenceService.addGeofences(any)).called(1);
    });

    test('when fetch fails, it emits an error state and eventually retries successfully', () {
      // Use fakeAsync to control Timers
      fakeAsync((async) {
        // ARRANGE
        final products = [Product(name: 'Test')];
        final successfulShopLocations = [
          ShopLocation(
            name: 'Retry Shop',
            latitude: 1.0,
            longitude: 1.0,
            products: products.map((p) => p.name).toList(),
          ),
        ];

        // Initial product load (triggers _onProductsChanged and thus _fetchProductsAndShops)
        when(mockProductRepository.getAllProducts()).thenAnswer((_) async => products);

        // --- First attempt: Fail ---
        when(
          mockProductRepository.findShopsForProducts(
            products,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenThrow(Exception('Network Error'));

        // --- Setup expectations for state changes ---
        expectLater(
          orchestrator.onStateChanged,
          // map to ensure distinct states for emitsInOrder
          emitsInOrder([
            // State 1: Initial loading
            isA<ShoppingState>()
                .having((s) => s.isLoading, 'isLoading', true)
                .having((s) => s.hasConnectionError, 'hasError', false)
                .having((s) => s.shopLocations, 'shopLocations', isEmpty),
            // State 2: Fails, error state
            isA<ShoppingState>()
                .having((s) => s.isLoading, 'isLoading', false)
                .having((s) => s.hasConnectionError, 'hasError', true)
                .having((s) => s.shopLocations, 'shopLocations', isEmpty),
            // State 3: Retry attempt starts (isLoading true again)
            isA<ShoppingState>()
                .having((s) => s.isLoading, 'isLoading', true)
                .having((s) => s.hasConnectionError, 'hasError', false),
            // Error should be cleared by new attempt
            // State 4: Retry succeeds
            isA<ShoppingState>()
                .having((s) => s.isLoading, 'isLoading', false)
                .having((s) => s.hasConnectionError, 'hasError', false)
                .having((s) => s.shopLocations, 'shopLocations', successfulShopLocations),
          ]),
        );

        // ACT: Trigger the initial fetch by calling the orchestrator's onProductsChanged callback
        orchestrator.onStateChanged; // Ensure stream is listened to before events.
        orchestrator.currentState; // Access current state to initialize if needed.
        // This simulates the initial state before product changes.

        // Simulate ProductProvider notifying orchestrator after loading products
        customMockProductProvider.productsInternal =
            products; // Assuming a way to set products for the test
        customMockProductProvider.triggerOnProductsChanged(); // Simulate the callback

        // Allow microtasks to complete for the first fetch attempt and error emission
        async.elapse(Duration.zero);

        // VERIFY: First attempt calls and failure
        verify(
          mockProductRepository.findShopsForProducts(
            products,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).called(1);
        verifyNever(mockGeofenceService.addGeofences(any));

        // --- ARRANGE for successful retry ---
        when(
          mockProductRepository.findShopsForProducts(
            products,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer((_) async => successfulShopLocations);
        when(mockGeofenceService.addGeofences(any)).thenAnswer((_) async => {});

        // ACT: Advance the timer for the first retry attempt

        log(
          'Advancing timer by 60 seconds for the first retry attempt...',
          name: '[ShoppingOrchestratorTest]',
        );
        async.elapse(const Duration(seconds: 60));

        // Allow microtasks for the retry to complete
        async.elapse(Duration.zero); // or async.elapse(Duration.zero);

        // VERIFY: Second attempt (retry) calls and success
        verify(
          mockProductRepository.findShopsForProducts(
            products,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).called(1); // Called once more (the retry)
        verify(
          mockGeofenceService.addGeofences(successfulShopLocations),
        ).called(1); // Now called on success

        when(
          mockProductRepository.findShopsForProducts(
            products,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenThrow(Exception('Should not be called again'));
        async.elapse(const Duration(hours: 2)); // Elapse well past max retry
        verifyNever(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ); // No more retries after success
      }); // End of fakeAsync
    });
  });

  group('chosen shops', () {
    const mega = TargetShop(
      shopId: 'osm:node:1',
      name: 'Mega Image',
      latitude: 44.5,
      longitude: 26.2,
    );
    const lidl = StoreChain(id: 'lidl', name: 'Lidl');
    final milk = Product(id: 1, name: 'lapte', targetShop: mega);
    final coffee = Product(id: 2, name: 'cafea');

    ShopLocation shop(String id, double latitude, List<String> products) => ShopLocation(
      shopId: id,
      name: id,
      latitude: latitude,
      longitude: 26.07,
      products: products,
    );

    Future<ShoppingState> load(List<Product> products) {
      customMockProductProvider.productsInternal = products;
      customMockProductProvider.triggerOnProductsChanged();
      return orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);
    }

    void verifyNoSearch() {
      verifyNever(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      );
    }

    test('are followed without a search', () async {
      final state = await load([milk]);

      expect(state.shopLocations.single.name, 'Mega Image');
      verifyNoSearch();
      final followed = verify(mockGeofenceService.addGeofences(captureAny)).captured.single;
      expect((followed as List<ShopLocation>).single.targetProducts, ['lapte']);
    });

    StockAnswer milkAt(String shopId, StockState state) => StockAnswer(
      products: {'lapte'},
      shops: [
        ShopLocation(
          shopId: shopId,
          name: 'Mega Image',
          latitude: 44.5,
          longitude: 26.2,
          products: ['lapte'],
          availability: {'lapte': state},
        ),
      ],
    );

    void answerStock(Future<StockAnswer> Function() answer) {
      when(
        mockProductRepository.findStock(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) => answer());
    }

    test('show their stock, without a search', () async {
      answerStock(() async => milkAt('osm:node:1', StockState.inStock));

      final state = await load([milk]);

      expect(state.shopLocations.single.availability, {'lapte': StockState.inStock});
      verifyNoSearch();
      verify(mockGeofenceService.addGeofences(any)).called(1);
      final updated = verify(mockGeofenceService.updateShops(captureAny)).captured.single;
      expect(updated, state.shopLocations);
    });

    test('the found shops do not wait for the stock of a chain without shops nearby', () async {
      final answer = Completer<StockAnswer>();
      answerStock(() => answer.future);
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer(
        (_) async => [
          shop('near', 44.461, ['cafea']),
        ],
      );
      final shown = orchestrator.onStateChanged.firstWhere((s) => s.shopLocations.isNotEmpty);

      final loaded = load([coffee, Product(id: 3, name: 'cheddar', targetChain: lidl)]);

      expect((await shown).shopLocations.single.name, 'near');
      answer.complete(const StockAnswer(products: {'cheddar'}));
      await loaded;
    });

    for (final others in [<Product>[], [coffee]]) {
      test('are shown before their stock is known (others: ${others.length})', () async {
        final answer = Completer<StockAnswer>();
        answerStock(() => answer.future);
        final shown = orchestrator.onStateChanged.firstWhere((s) => s.shopLocations.isNotEmpty);

        final loaded = load([milk, ...others]);

        expect((await shown).shopLocations.single.name, 'Mega Image');
        expect((await shown).shopLocations.single.availability, isEmpty);
        answer.complete(milkAt('osm:node:1', StockState.soldHere));
        expect((await loaded).shopLocations.single.availability, {'lapte': StockState.soldHere});
      });
    }

    test('show their stock even if the search fails', () async {
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) async => throw Exception('offline'));
      answerStock(() async => milkAt('osm:node:1', StockState.inStock));
      final errors = <bool>[];
      orchestrator.onStateChanged.listen((s) => errors.add(s.hasConnectionError));

      final state = await load([milk, coffee]);

      expect(state.hasConnectionError, isTrue);
      expect(state.shopLocations.single.availability, {'lapte': StockState.inStock});
      await pumpEventQueue();
      expect(errors, [false, false, true]);
    });

    test('show their stock without a location', () async {
      when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);
      answerStock(() async => milkAt('osm:node:1', StockState.inStock));

      final state = await load([milk, coffee]);

      expect(state.shopLocations.single.availability, {'lapte': StockState.inStock});
      verify(mockProductRepository.findStock([milk])).called(1);
      verifyNoSearch();
    });

    test('days without internet never lead to more than one request per hour', () {
      fakeAsync((async) {
        var requests = 0;
        answerStock(() async {
          requests++;
          throw Exception('offline');
        });
        customMockProductProvider.productsInternal = [milk];
        customMockProductProvider.triggerOnProductsChanged();
        async.elapse(const Duration(hours: 2));
        requests = 0;

        async.elapse(const Duration(days: 5));

        expect(requests, inInclusiveRange(119, 120));
      });
    });

    test('ask for the stock again after longer and longer pauses, until it is read', () {
      fakeAsync((async) {
        var requests = 0;
        var isOffline = true;
        answerStock(() async {
          requests++;
          if (isOffline) throw Exception('offline');
          return milkAt('osm:node:1', StockState.inStock);
        });
        customMockProductProvider.productsInternal = [milk];
        customMockProductProvider.triggerOnProductsChanged();
        async.flushMicrotasks();
        expect(orchestrator.currentState.hasConnectionError, isTrue);
        expect(requests, 1);

        async.elapse(const Duration(seconds: 60));
        expect(requests, 2);
        async.elapse(const Duration(seconds: 119));
        expect(requests, 2);
        isOffline = false;
        async.elapse(const Duration(seconds: 1));
        expect(requests, 3);
        expect(orchestrator.currentState.hasConnectionError, isFalse);
        expect(orchestrator.currentState.shopLocations.single.availability, {
          'lapte': StockState.inStock,
        });

        async.elapse(const Duration(hours: 3));
        expect(requests, 3);
      });
    });

    test('only their products are asked, next to the search for the others', () async {
      final cheddar = Product(id: 3, name: 'cheddar', targetChain: lidl);

      await load([milk, coffee, cheddar]);

      final asked = verify(
        mockProductRepository.findStock(captureAny, latitude: 44.46, longitude: 26.07),
      ).captured.single;
      expect(asked, [milk, cheddar]);
    });

    test('keep the last known stock when it cannot be read again', () async {
      answerStock(() async => milkAt('osm:node:1', StockState.inStock));
      await load([milk, coffee]);
      answerStock(() async => throw Exception('offline'));

      final state = await load([milk, coffee]);

      expect(state.hasConnectionError, isFalse);
      expect(state.shopLocations.single.availability, {'lapte': StockState.inStock});
    });

    test('a failed stock request is repeated alone, without another search', () {
      fakeAsync((async) {
        var requests = 0;
        answerStock(() async {
          requests++;
          if (requests < 3) throw Exception('down');
          return milkAt('osm:node:1', StockState.inStock);
        });
        customMockProductProvider.productsInternal = [milk, coffee];
        customMockProductProvider.triggerOnProductsChanged();
        async.flushMicrotasks();
        final states = <ShoppingState>[];
        orchestrator.onStateChanged.listen(states.add);

        async.elapse(const Duration(hours: 1));

        expect(requests, 3);
        verify(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).called(1);
        expect(states.any((s) => s.hasConnectionError), isFalse);
        expect(states.last.isLoading, isFalse);
        expect(states.last.shopLocations.single.availability, {'lapte': StockState.inStock});
      });
    });

    test('the stock is asked again soon after a long outage of the search', () {
      fakeAsync((async) {
        var isOffline = true;
        var requests = 0;
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer((_) async => isOffline ? throw Exception('offline') : []);
        answerStock(() async {
          requests++;
          throw Exception('offline');
        });
        customMockProductProvider.productsInternal = [milk, coffee];
        customMockProductProvider.triggerOnProductsChanged();
        async.elapse(const Duration(hours: 10));
        isOffline = false;
        requests = 0;

        async.elapse(const Duration(hours: 2));

        expect(orchestrator.currentState.hasConnectionError, isFalse);
        expect(requests, greaterThan(5));
      });
    });

    test('a list changed during the repeated stock request ignores its answer', () {
      fakeAsync((async) {
        final late = Completer<StockAnswer>();
        final answers = [
          () async => throw Exception('down'),
          () => late.future,
          () async => milkAt('osm:node:1', StockState.soldHere),
        ];
        answerStock(() => answers.removeAt(0)());
        customMockProductProvider.productsInternal = [milk];
        customMockProductProvider.triggerOnProductsChanged();
        async.elapse(const Duration(seconds: 61));
        expect(answers, hasLength(1));

        customMockProductProvider.triggerOnProductsChanged();
        async.flushMicrotasks();
        late.complete(milkAt('osm:node:1', StockState.inStock));
        async.flushMicrotasks();

        expect(orchestrator.currentState.shopLocations.single.availability, {
          'lapte': StockState.soldHere,
        });
      });
    });

    test('forget the stock of the shop chosen before', () async {
      const penny = TargetShop(shopId: 'osm:way:2', name: 'Penny', latitude: 1, longitude: 1);
      answerStock(() async => milkAt('osm:node:1', StockState.inStock));
      await load([milk]);
      answerStock(() async => throw Exception('offline'));

      final state = await load([Product(id: 1, name: 'lapte', targetShop: penny)]);

      expect(state.shopLocations.single.name, 'Penny');
      expect(state.shopLocations.single.availability, isEmpty);
    });

    test('a list without chosen shops asks for no stock', () async {
      await load([coffee]);

      final asked = verify(
        mockProductRepository.findStock(
          captureAny,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).captured.single;
      expect(asked, isEmpty);
    });

    test('only the other products are searched', () async {
      final found = shop('osm:node:9', 44.46, ['cafea']);
      when(
        mockProductRepository.findShopsForProducts(
          [coffee],
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) async => [found]);

      final state = await load([milk, coffee]);

      expect(state.shopLocations.map((s) => s.name), ['osm:node:9', 'Mega Image']);
    });

    for (final keepTarget in [true, false]) {
      test('offline refresh drops deleted products (keep target: $keepTarget)', () async {
        var offline = false;
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer((_) async {
          if (offline) throw Exception('offline');
          return [
            shop('osm:node:9', 44.46, ['cafea', 'paine']),
          ];
        });
        await load([milk, coffee, Product(name: 'paine')]);
        offline = true;
        final state = await load([if (keepTarget) milk, coffee]);
        expect(state.hasConnectionError, isTrue);
        final followed =
            verify(mockGeofenceService.addGeofences(captureAny)).captured.last
                as List<ShopLocation>;
        expect(followed.expand((s) => s.products), ['cafea', if (keepTarget) 'lapte']);
      });
    }

    test('are followed when the search fails', () async {
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenThrow(Exception('offline'));

      final state = await load([milk, coffee]);

      expect(state.hasConnectionError, isTrue);
      expect(state.shopLocations.single.name, 'Mega Image');
      verify(mockGeofenceService.addGeofences(any)).called(1);
    });

    test('are followed before the first location', () async {
      when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);

      final state = await load([milk, coffee]);

      expect(state.shopLocations.single.name, 'Mega Image');
      verifyNoSearch();
    });

    test('can be picked from the shops already found, closest first', () async {
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer(
        (_) async => [
          shop('far', 44.48, ['cafea']),
          shop('near', 44.461, ['cafea']),
          shop('other', 44.46, ['ceai']),
        ],
      );
      await load([coffee]);
      clearInteractions(mockProductRepository);

      final nearby = await orchestrator.findShopsFor(coffee);

      expect(nearby.map((n) => n.shop.name), ['near', 'far']);
      expect(nearby.first.distance, closeTo(111, 2));
      verifyNoSearch();
    });

    test('known shops are listed without a new search, closest first', () async {
      expect(await orchestrator.knownShops(), isEmpty);
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer(
        (_) async => [
          shop('far', 44.48, ['cafea']),
          shop('near', 44.461, ['cafea']),
        ],
      );
      await load([coffee]);
      clearInteractions(mockProductRepository);

      final known = await orchestrator.knownShops();

      expect(known.map((nearby) => nearby.shop.name), ['near', 'far']);
      verifyNoSearch();
    });

    group('refreshing the stock', () {
      ShopLocation company(String id, Map<String, StockState> stock, {double latitude = 44.461}) =>
          ShopLocation(
            shopId: id,
            name: id,
            latitude: latitude,
            longitude: 26.07,
            products: stock.keys.toList(),
            availability: stock,
            source: 'company',
          );

      void foundShops(Future<List<ShopLocation>> Function() answer) {
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer((_) => answer());
      }

      List<Product> askedProducts() =>
          verify(
                mockProductRepository.findStock(
                  captureAny,
                  latitude: anyNamed('latitude'),
                  longitude: anyNamed('longitude'),
                ),
              ).captured.last
              as List<Product>;

      test('asks for every product, without a search', () async {
        foundShops(
          () async => [
            company('osm:node:9', {'cafea': StockState.inStock}),
          ],
        );
        await load([milk, coffee]);
        clearInteractions(mockProductRepository);
        clearInteractions(mockGeofenceService);
        answerStock(
          () async => StockAnswer(
            products: {'lapte', 'cafea'},
            shops: [
              ...milkAt('osm:node:1', StockState.inStock).shops,
              company('osm:node:9', {'cafea': StockState.oldStock}),
            ],
          ),
        );
        final loading = <bool>[];
        orchestrator.onStateChanged.listen((s) => loading.add(s.isLoading));

        expect(await orchestrator.refreshStock(), StockRefresh.done);

        expect(askedProducts(), unorderedEquals([milk, coffee]));
        verifyNoSearch();
        verifyNever(mockGeofenceService.addGeofences(any));
        final shops = orchestrator.currentState.shopLocations;
        expect({for (final s in shops) s.shopId: s.availability}, {
          'osm:node:9': {'cafea': StockState.oldStock},
          'osm:node:1': {'lapte': StockState.inStock},
        });
        await pumpEventQueue();
        expect(loading, [true, false]);
      });

      test('does not move the pin of a chosen shop, so it is not announced twice', () async {
        await load([milk]);
        clearInteractions(mockGeofenceService);
        answerStock(
          () async => StockAnswer(
            products: {'lapte'},
            shops: [
              company('osm:node:1', {'lapte': StockState.inStock}, latitude: 44.5004),
            ],
          ),
        );

        await orchestrator.refreshStock();

        final pin = orchestrator.currentState.shopLocations.single;
        expect((pin.latitude, pin.longitude), (mega.latitude, mega.longitude));
        expect(pin.availability, {'lapte': StockState.inStock});
        verifyNever(mockGeofenceService.addGeofences(any));
      });

      test('follows a shop that just got the product', () async {
        await load([coffee]);
        clearInteractions(mockGeofenceService);
        answerStock(
          () async => StockAnswer(
            products: {'cafea'},
            shops: [
              company('osm:node:9', {'cafea': StockState.inStock}),
            ],
          ),
        );

        await orchestrator.refreshStock();

        final followed =
            verify(mockGeofenceService.addGeofences(captureAny)).captured.single
                as List<ShopLocation>;
        expect(followed.single.shopId, 'osm:node:9');
        expect(orchestrator.currentState.shopLocations, followed);
      });

      test('without internet keeps what is known', () async {
        foundShops(
          () async => [
            company('osm:node:9', {'cafea': StockState.inStock}),
          ],
        );
        await load([coffee]);
        answerStock(() async => throw Exception('offline'));

        expect(await orchestrator.refreshStock(), StockRefresh.failed);

        expect(orchestrator.currentState.isLoading, isFalse);
        expect(orchestrator.currentState.hasConnectionError, isFalse);
        expect(orchestrator.currentState.shopLocations.single.availability, {
          'cafea': StockState.inStock,
        });
      });

      test('searches again if the last search failed', () async {
        foundShops(() async => throw Exception('offline'));
        await load([coffee]);
        foundShops(
          () async => [
            company('osm:node:9', {'cafea': StockState.inStock}),
          ],
        );

        expect(await orchestrator.refreshStock(), StockRefresh.done);

        expect(orchestrator.currentState.shopLocations.single.shopId, 'osm:node:9');
      });

      test('without a location asks only for the chosen shops', () async {
        await load([milk, coffee]);
        clearInteractions(mockProductRepository);
        when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);

        expect(await orchestrator.refreshStock(), StockRefresh.noLocation);

        expect(askedProducts(), [milk]);
      });

      test('does not say it is done when nothing could be read', () async {
        when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);
        await load([coffee]);
        expect(await orchestrator.refreshStock(), StockRefresh.noLocation);

        when(mockLocationService.getCurrentLocation()).thenAnswer(
          (_) async =>
              const AppLocation(latitude: 44.46, longitude: 26.07, accuracy: 5, isMoving: false),
        );
        foundShops(() async => throw Exception('offline'));
        answerStock(() async => throw Exception('offline'));
        await load([milk, coffee]);
        foundShops(() async => []);

        expect(await orchestrator.refreshStock(), StockRefresh.failed);
      });

      test('does not show an old error while it runs', () async {
        answerStock(() async => throw Exception('offline'));
        expect((await load([milk])).hasConnectionError, isTrue);
        answerStock(() async => milkAt('osm:node:1', StockState.inStock));
        final errors = <bool>[];
        orchestrator.onStateChanged.listen((s) => errors.add(s.hasConnectionError));

        expect(await orchestrator.refreshStock(), StockRefresh.done);

        await pumpEventQueue();
        expect(errors, isNot(contains(true)));
      });

      test('searches again after a long way without a search', () async {
        await load([coffee]);
        clearInteractions(mockProductRepository);
        when(mockLocationService.getCurrentLocation()).thenAnswer(
          (_) async =>
              const AppLocation(latitude: 44.49, longitude: 26.07, accuracy: 5, isMoving: false),
        );

        expect(await orchestrator.refreshStock(), StockRefresh.done);

        verify(
          mockProductRepository.findShopsForProducts([coffee], latitude: 44.49, longitude: 26.07),
        ).called(1);
      });

      for (final products in [
        [coffee],
        [milk],
      ]) {
        test('many tries without internet do not delay the next one (${products.single.name})', () {
          fakeAsync((async) {
            foundShops(() async => throw Exception('offline'));
            answerStock(() async => throw Exception('offline'));
            customMockProductProvider.productsInternal = products;
            customMockProductProvider.triggerOnProductsChanged();
            async.flushMicrotasks();
            for (var i = 0; i < 8; i++) {
              orchestrator.refreshStock();
              async.flushMicrotasks();
            }
            foundShops(() async => []);
            answerStock(() async => milkAt('osm:node:1', StockState.inStock));
            var updates = 0;
            orchestrator.onStateChanged.listen((_) => updates++);

            async.elapse(const Duration(seconds: 61));

            expect(updates, greaterThan(0));
            expect(orchestrator.currentState.hasConnectionError, isFalse);
          });
        });
      }

      test('does not start a second request during the automatic one', () {
        fakeAsync((async) {
          final late = Completer<StockAnswer>();
          final answers = [
            () async => throw Exception('offline'),
            () => late.future,
          ];
          answerStock(() => answers.removeAt(0)());
          customMockProductProvider.productsInternal = [milk];
          customMockProductProvider.triggerOnProductsChanged();
          async.elapse(const Duration(seconds: 61));
          expect(answers, isEmpty);
          expect(orchestrator.currentState.isLoading, isTrue);

          StockRefresh? refreshed;
          orchestrator.refreshStock().then((result) => refreshed = result);
          async.flushMicrotasks();
          expect(refreshed, StockRefresh.skipped);
          late.complete(milkAt('osm:node:1', StockState.inStock));
          async.flushMicrotasks();

          expect(orchestrator.currentState.isLoading, isFalse);
          expect(orchestrator.currentState.hasConnectionError, isFalse);
          expect(orchestrator.currentState.shopLocations.single.availability, {
            'lapte': StockState.inStock,
          });
        });
      });

      test('at resume is skipped if the stock was just read', () async {
        await load([milk]);
        clearInteractions(mockProductRepository);

        expect(await orchestrator.refreshStock(onlyIfOld: true), StockRefresh.skipped);

        verifyNever(
          mockProductRepository.findStock(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        );
        expect(await orchestrator.refreshStock(), StockRefresh.done);
      });

      test('at resume is not skipped after a failed search', () async {
        await load([coffee]);
        foundShops(() async => throw Exception('offline'));
        await load([coffee, Product(id: 5, name: 'ceai')]);
        foundShops(() async => []);

        expect(await orchestrator.refreshStock(onlyIfOld: true), StockRefresh.done);
        expect(orchestrator.currentState.hasConnectionError, isFalse);
      });

      test('after a failure is repeated for every product', () {
        fakeAsync((async) {
          foundShops(
            () async => [
              company('osm:node:9', {'cafea': StockState.inStock}),
            ],
          );
          customMockProductProvider.productsInternal = [milk, coffee];
          customMockProductProvider.triggerOnProductsChanged();
          async.flushMicrotasks();
          answerStock(() async => throw Exception('offline'));
          orchestrator.refreshStock();
          async.flushMicrotasks();
          answerStock(
            () async => StockAnswer(
              products: {'lapte', 'cafea'},
              shops: [
                company('osm:node:9', {'cafea': StockState.soldHere}),
              ],
            ),
          );

          async.elapse(const Duration(seconds: 61));

          expect(askedProducts(), unorderedEquals([milk, coffee]));
          expect(orchestrator.currentState.shopLocations.first.availability, {
            'cafea': StockState.soldHere,
          });
        });
      });

      test('announces a product that a shop on the map just got', () async {
        foundShops(
          () async => [
            company('osm:node:9', {'cafea': StockState.inStock}),
          ],
        );
        final tea = Product(id: 5, name: 'ceai');
        await load([coffee, tea]);
        clearInteractions(mockGeofenceService);
        StockAnswer teaAt(StockState state) => StockAnswer(
          products: {'cafea', 'ceai'},
          shops: [
            company('osm:node:9', {'cafea': StockState.inStock, 'ceai': state}),
          ],
        );

        answerStock(() async => teaAt(StockState.soldHere));
        await orchestrator.refreshStock();
        final followed =
            verify(mockGeofenceService.addGeofences(captureAny)).captured.single
                as List<ShopLocation>;
        expect(followed.single.products, ['cafea', 'ceai']);

        answerStock(() async => teaAt(StockState.inStock));
        await orchestrator.refreshStock();
        verifyNever(mockGeofenceService.addGeofences(any));
      });

      test('is skipped for an empty list and during a search', () async {
        expect(await orchestrator.refreshStock(), StockRefresh.skipped);
        final search = Completer<List<ShopLocation>>();
        foundShops(() => search.future);
        final loaded = load([coffee]);

        expect(await orchestrator.refreshStock(), StockRefresh.skipped);

        search.complete([]);
        await loaded;
      });

      test('is dropped when the list changes meanwhile', () async {
        await load([milk]);
        clearInteractions(mockProductRepository);
        final late = Completer<StockAnswer>();
        answerStock(() => late.future);
        final refreshed = orchestrator.refreshStock();
        await untilCalled(
          mockProductRepository.findStock(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        );
        answerStock(() async => milkAt('osm:node:1', StockState.soldHere));

        await load([milk]);
        late.complete(milkAt('osm:node:1', StockState.inStock));

        expect(await refreshed, StockRefresh.skipped);
        expect(orchestrator.currentState.shopLocations.single.availability, {
          'lapte': StockState.soldHere,
        });
        expect(orchestrator.currentState.isLoading, isFalse);
      });
    });

    test('changing one searches for other shops', () async {
      await load([milk]);
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer(
        (_) async => [
          shop('near', 44.461, ['lapte']),
        ],
      );

      final nearby = await orchestrator.findShopsFor(milk);

      expect(nearby.single.shop.name, 'near');
      expect(orchestrator.currentState.shopLocations.single.name, 'Mega Image');
    });

    test(
      'a chain is searched at the first location, even for a product without a category',
      () async {
        final cheddar = Product(id: 3, name: 'cheddar', targetChain: lidl);
        when(
          mockProductRepository.resolveCategories(any),
        ).thenAnswer((_) async => {'cheddar': const ProductCategory.missing()});
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenAnswer(
          (_) async => [
            ShopLocation(
              name: 'Lidl',
              latitude: 44.461,
              longitude: 26.07,
              products: [],
              chainId: 'lidl',
            ),
          ],
        );

        when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);
        await load([cheddar]);
        verifyNoSearch();

        when(mockLocationService.userLocation).thenReturn(
          AppLocation(
            latitude: 44.46,
            longitude: 26.07,
            accuracy: 5,
            isMoving: true,
            timestamp: DateTime.now(),
          ),
        );
        final onLocation =
            verify(mockLocationService.addListener(captureAny)).captured.single as void Function();
        onLocation();
        final state = await orchestrator.onStateChanged.firstWhere((s) => !s.isLoading);

        expect(state.shopLocations.single.chainProducts, ['cheddar']);
        expect(state.shopLocations.single.products, ['cheddar']);
      },
    );

    test('a product with a chain can pick from all the shops', () async {
      await orchestrator.findShopsFor(Product(id: 3, name: 'cheddar', targetChain: lidl));

      final searched =
          verify(
                mockProductRepository.findShopsForProducts(
                  captureAny,
                  latitude: anyNamed('latitude'),
                  longitude: anyNamed('longitude'),
                ),
              ).captured.single
              as List<Product>;
      expect((searched.single.name, searched.single.targetChain), ('cheddar', null));
    });

    test('cannot be picked without a location', () async {
      when(mockLocationService.getCurrentLocation()).thenAnswer((_) async => null);

      await expectLater(
        orchestrator.findShopsFor(coffee),
        throwsA(isA<LocationUnavailableException>()),
      );
    });
  });

  group('shutdown', () {
    setUp(() {
      when(mockGeofenceService.stopMonitoring()).thenAnswer((_) async {});
      when(mockLocationService.stopTracking()).thenAnswer((_) async {});
    });

    test('stops geofence monitoring before location tracking', () async {
      await orchestrator.shutdown();

      verifyInOrder([mockGeofenceService.stopMonitoring(), mockLocationService.stopTracking()]);
    });

    test('stops reacting to location and product changes', () async {
      final listener =
          verify(mockLocationService.addListener(captureAny)).captured.single as void Function();

      await orchestrator.shutdown();

      verify(mockLocationService.removeListener(listener)).called(1);
      expect(customMockProductProvider.onProductsChanged, isNull);
    });

    test('ignores a search completed after shutdown', () async {
      final result = Completer<List<ShopLocation>>();
      when(
        mockProductRepository.findShopsForProducts(
          any,
          latitude: anyNamed('latitude'),
          longitude: anyNamed('longitude'),
        ),
      ).thenAnswer((_) => result.future);
      customMockProductProvider.productsInternal = [Product(name: 'Milk')];
      customMockProductProvider.triggerOnProductsChanged();
      await pumpEventQueue();
      await orchestrator.shutdown();
      result.complete([]);
      await pumpEventQueue();
      verifyNever(mockGeofenceService.addGeofences(any));
    });

    test('drains a running geofence update before stopping monitoring', () async {
      final pending = Completer<void>();
      when(mockGeofenceService.addGeofences(any)).thenAnswer((_) => pending.future);
      customMockProductProvider.triggerOnProductsChanged();
      await pumpEventQueue();
      final stopping = orchestrator.shutdown();
      await pumpEventQueue();
      verifyNever(mockGeofenceService.stopMonitoring());
      pending.complete();
      await stopping;
      verify(mockGeofenceService.stopMonitoring()).called(1);
    });

    test('cancels a pending retry', () {
      fakeAsync((async) {
        customMockProductProvider.productsInternal = [Product(name: 'Milk')];
        when(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        ).thenThrow(Exception('offline'));
        customMockProductProvider.triggerOnProductsChanged();
        async.flushMicrotasks();
        clearInteractions(mockProductRepository);

        orchestrator.shutdown();
        async.flushMicrotasks();
        async.elapse(const Duration(hours: 2));

        verifyNever(
          mockProductRepository.findShopsForProducts(
            any,
            latitude: anyNamed('latitude'),
            longitude: anyNamed('longitude'),
          ),
        );
      });
    });
  });
}

class CustomMockProductProvider extends Mock implements ProductProvider {
  List<Product> productsInternal = [];
  bool _isInitialized = false;
  void Function()? _onProductsChangedCallback; // Stores the callback from ShoppingOrchestrator

  @override
  UnmodifiableListView<Product> get products => UnmodifiableListView(productsInternal);

  @override
  bool get isInitialized => _isInitialized;

  void setInitialized(bool initialized) {
    _isInitialized = initialized;
  }

  @override
  set onProductsChanged(void Function()? callback) {
    _onProductsChangedCallback = callback; // ShoppingOrchestrator passes its method here
    log('CustomMockProductProvider: onProductsChanged callback set.', name: '[TestSetup]');
  }

  @override
  void Function()? get onProductsChanged => _onProductsChangedCallback;

  // Call this in your test's ACT phase
  void triggerOnProductsChanged() {
    log('CustomMockProductProvider: triggerOnProductsChanged called.', name: '[TestSetup]');
    if (_onProductsChangedCallback != null) {
      _onProductsChangedCallback!(); // This executes ShoppingOrchestrator._onProductsChanged
    } else {
      log(
        'CustomMockProductProvider: WARNING - triggerOnProductsChanged called but no callback was set!',
        name: '[TestSetup]',
      );
    }
  }

  @override
  Future<void> loadInitialData() async {
    setInitialized(true);
    // If your actual ProductProvider.loadInitialData calls onProductsChanged, simulate that:
    // log('CustomMockProductProvider: loadInitialData triggering onProductsChanged.', name: '[TestSetup]');
    // triggerOnProductsChanged();
  }

  @override
  Future<void> addProduct(String name, {StoreChoice store = const StoreChoice.anywhere()}) async {
    /* Mock if needed */
  }

  @override
  Future<void> deleteProduct(int productId) async {
    /* Mock if needed */
  }
}
