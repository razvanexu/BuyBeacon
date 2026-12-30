import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:ui';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/notification_state.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/notification_decision_service.dart';
import 'package:buy_beacon/services/notification_service.dart';
import 'package:buy_beacon/services/notification_state_store.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';

import 'notification_decision_service_test.mocks.dart';

class InMemoryNotificationStateStore extends NotificationStateStore {
  Object? saved = <String, dynamic>{'known': [], 'alerts': <String, dynamic>{}, 'reminders': []};

  @override
  Future<NotificationState> load() async =>
      NotificationState.fromJson(jsonDecode(jsonEncode(saved)));

  @override
  Future<void> save(NotificationState state) async => saved = state.toJson();
}

typedef ShownNotification = ({
  int id,
  String title,
  String body,
  Color color,
  String icon,
  bool silent,
  String? payload,
});

class FakeNotificationService extends Fake implements NotificationService {
  final List<ShownNotification> shown = [];
  final Map<int, ShownNotification> onScreen = {};
  bool canReadScreen = true;

  List<String> get screen => [
    for (final notification in onScreen.values) '${notification.title}: ${notification.body}',
  ];

  void dismiss(String title) => onScreen.removeWhere((_, shown) => shown.title == title);

  @override
  Future<void> showNotification({
    required int id,
    required String title,
    required String body,
    required Color color,
    required String icon,
    bool silent = false,
    String? payload,
  }) async {
    final notification = (
      id: id,
      title: title,
      body: body,
      color: color,
      icon: icon,
      silent: silent,
      payload: payload,
    );
    shown.add(notification);
    onScreen[id] = notification;
  }

  @override
  Future<void> cancelNotification(int id) async => onScreen.remove(id);

  @override
  Future<Set<int>?> activeReminderIds() async => canReadScreen ? onScreen.keys.toSet() : null;
}

@GenerateMocks([GeofenceService, LocationService, ProductRepository, ProductProvider])
void main() {
  const categories = {
    'paine': ProductCategory(id: 'fb-2-1-3', shopGroup: 'fb-2-1'),
    'lapte': ProductCategory(id: 'fb-2-6-9', shopGroup: 'fb-2-6'),
    'baterie': ProductCategory(id: 'el-1', shopGroup: 'el'),
  };

  late MockGeofenceService geofenceService;
  late FakeNotificationService notifications;
  late MockLocationService locationService;
  late MockProductRepository productRepository;
  late MockProductProvider productProvider;
  late SettingsService settingsService;
  late StreamController<AppGeofenceEvent> events;
  late StreamController<void> updates;
  late InMemoryNotificationStateStore stateStore;
  late Map<String, ShopLocation> geofences;
  late List<String> nearby;
  late Set<String> inside;
  late Map<String, ShopLocation> addedShops;
  late List<String>? listedNames;
  late NotificationDecisionService service;
  late DateTime now;

  NotificationDecisionService createService() {
    return NotificationDecisionService(
      geofenceService: geofenceService,
      notificationService: notifications,
      locationService: locationService,
      productRepository: productRepository,
      productProvider: productProvider,
      settingsService: settingsService,
      stateStore: stateStore,
      clock: () => now,
    );
  }

  List<Product> listedProducts() {
    final products = <String, Product>{
      for (final name in listedNames ?? const <String>[]) name: Product(name: name),
    };
    for (final shop in geofences.values) {
      for (final name in shop.products) {
        if (listedNames?.contains(name) == false) continue;
        products[name] = Product(
          name: name,
          targetShop: shop.targetProducts.contains(name)
              ? TargetShop(
                  shopId: shop.shopId!,
                  name: shop.name,
                  latitude: shop.latitude,
                  longitude: shop.longitude,
                )
              : null,
          targetChain: shop.chainProducts.contains(name)
              ? StoreChain(id: shop.chainId!, name: shop.chainId!)
              : null,
        );
      }
    }
    return products.values.toList();
  }

  void moveTo(double latitude) {
    when(locationService.getCurrentLocation()).thenAnswer(
      (_) async => AppLocation(latitude: latitude, longitude: 26.07, accuracy: 5, isMoving: true),
    );
  }

  setUp(() {
    geofenceService = MockGeofenceService();
    notifications = FakeNotificationService();
    locationService = MockLocationService();
    productRepository = MockProductRepository();
    productProvider = MockProductProvider();
    FlutterSecureStorage.setMockInitialValues({});
    settingsService = SettingsService();
    events = StreamController<AppGeofenceEvent>.broadcast();
    updates = StreamController<void>.broadcast();
    stateStore = InMemoryNotificationStateStore();
    geofences = {};
    nearby = [];
    inside = {};
    addedShops = {};
    listedNames = null;
    now = DateTime(2026, 12, 13, 10);

    when(geofenceService.onGeofenceEvent).thenAnswer((_) => events.stream);
    when(geofenceService.geofenceData).thenAnswer((_) => geofences);
    when(
      geofenceService.activeGeofenceIdentifiers,
    ).thenAnswer((_) => {...inside, ...nearby});
    when(geofenceService.isUpdating).thenReturn(false);
    when(geofenceService.isInside(any)).thenAnswer((invocation) {
      final shop = invocation.positionalArguments.single as ShopLocation;
      return {
        ...inside,
        ...nearby,
      }.any((name) => (geofences[name] ?? addedShops[name]!).isSameShop(shop));
    });
    when(productProvider.isInitialized).thenReturn(true);
    when(productProvider.products).thenAnswer((_) => UnmodifiableListView(listedProducts()));
    when(geofenceService.onShopsUpdated).thenAnswer((_) => updates.stream);
    when(
      geofenceService.nearbyShops,
    ).thenAnswer((_) => nearby.map((name) => geofences[name]!).toList());
    moveTo(44.45);
    when(locationService.userLocation).thenReturn(null);
    when(productRepository.resolveCategories(any)).thenAnswer((_) async => categories);

    service = createService();
  });

  tearDown(() {
    updates.close();
    service.dispose();
    events.close();
  });

  void addShop(String name, double offset, List<String> products) {
    geofences[name] = ShopLocation(
      name: name,
      latitude: 44.45 + offset,
      longitude: 26.07,
      products: products,
    );
    addedShops[name] = geofences[name]!;
  }

  void enter(FakeAsync async, List<String> names) {
    for (final name in names) {
      inside.add(name);
      events.add(AppGeofenceEvent(identifier: name, action: GeofenceAction.enter));
    }
    async.flushMicrotasks();
    async.elapse(const Duration(seconds: 6));
  }

  void leave(FakeAsync async, String name) {
    inside.remove(name);
    events.add(AppGeofenceEvent(identifier: name, action: GeofenceAction.exit));
    async.flushMicrotasks();
    async.elapse(const Duration(seconds: 6));
  }

  void update(FakeAsync async) {
    updates.add(null);
    async.flushMicrotasks();
    async.elapse(const Duration(seconds: 6));
  }

  void verifyShown(
    CategoryStyle style,
    String shop,
    String products, {
    required bool silent,
    String? key,
    String? title,
    String? body,
  }) {
    expect(notifications.shown, isNotEmpty, reason: 'nothing more was shown');
    expect(notifications.shown.removeAt(0), (
      id: NotificationDecisionService.notificationIdFor(
        key ?? '${geofences[shop]!.key}|${style.name}',
      ),
      title: title ?? shop,
      body: body ?? 'Posibil: $products',
      color: style.notificationColor,
      icon: style.notificationIcon,
      silent: silent,
      payload: shop,
    ));
  }

  void expectNothingElse() => expect(notifications.shown, isEmpty);

  test('sends one notification per shop group, for its closest shop', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Far grocery', 0.003, ['paine']);
      addShop('Near grocery', 0.001, ['paine']);
      addShop('Electronics', 0.004, ['baterie']);

      enter(async, ['Far grocery', 'Near grocery', 'Electronics']);

      verifyShown(CategoryStyle.food, 'Near grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Electronics', 'baterie', silent: false);
      expectNothingElse();
    });
  });

  test('a shop closest for several categories gets one notification for each', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Mixed', 0.001, ['paine', 'baterie']);

      enter(async, ['Mixed']);

      verifyShown(CategoryStyle.food, 'Mixed', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Mixed', 'baterie', silent: false);
      expectNothingElse();
    });
  });

  test('replaces silently within 20 minutes, then alerts again', () {
    fakeAsync((async) {
      service.initialize();
      addShop('First', 0.001, ['paine']);
      addShop('Second', 0.001, ['paine']);
      addShop('Third', 0.001, ['paine']);

      enter(async, ['First']);
      now = now.add(const Duration(minutes: 19));
      enter(async, ['Second']);
      now = now.add(const Duration(minutes: 1));
      enter(async, ['Third']);

      verifyShown(CategoryStyle.food, 'First', 'paine', silent: false);
      verifyShown(CategoryStyle.food, 'Second', 'paine', silent: true);
      verifyShown(CategoryStyle.food, 'Third', 'paine', silent: false);
    });
  });

  test('the pause of one group does not silence another', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      addShop('Electronics', 0.001, ['baterie']);

      enter(async, ['Grocery']);
      now = now.add(const Duration(minutes: 5));
      enter(async, ['Electronics']);

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Electronics', 'baterie', silent: false);
    });
  });

  test('food groups with the same closest shop get one notification', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['lapte', 'paine']);

      enter(async, ['Grocery']);

      verifyShown(
        CategoryStyle.food,
        'Grocery',
        'lapte, paine',
        silent: false,
      );
      expectNothingElse();
    });
  });

  test('a joined notification alerts when one of its groups is new', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Bakery', 0.001, ['paine']);
      addShop('Grocery', 0.001, ['paine', 'lapte']);

      enter(async, ['Bakery']);
      now = now.add(const Duration(minutes: 5));
      enter(async, ['Grocery']);
      now = now.add(const Duration(minutes: 5));
      enter(async, ['Grocery']);

      const products = 'paine, lapte';
      verifyShown(CategoryStyle.food, 'Bakery', 'paine', silent: false);
      verifyShown(CategoryStyle.food, 'Grocery', products, silent: false);
      verifyShown(CategoryStyle.food, 'Grocery', products, silent: true);
    });
  });

  test('the notification says first what is in stock', () {
    fakeAsync((async) {
      service.initialize();
      geofences['Corner'] = ShopLocation(
        name: 'Corner',
        latitude: 44.451,
        longitude: 26.07,
        products: ['paine', 'lapte'],
        availability: const {'paine': StockState.soldHere, 'lapte': StockState.inStock},
      );

      enter(async, ['Corner']);

      verifyShown(
        CategoryStyle.food,
        'Corner',
        'paine, lapte',
        silent: false,
        body: 'În stoc: lapte. Vândute aici: paine',
      );
    });
  });

  group('a company store that sells only a part of the products', () {
    setUp(() {
      when(productRepository.resolveCategories(any)).thenAnswer(
        (_) async => {
          ...categories,
          'iaurt': const ProductCategory(id: 'fb-2-6-8', shopGroup: 'fb-2-6'),
          'unt': const ProductCategory(id: 'fb-2-6-1', shopGroup: 'fb-2-6'),
        },
      );
    });

    test('is announced next to the shop with the other products, with one sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);

        enter(async, ['Company', 'Grocery']);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(CategoryStyle.food, 'Grocery', 'iaurt', silent: true);
        expectNothingElse();
      });
    });

    test('takes its product out of the notification of the other shop', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte', 'iaurt']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Grocery', 'Company'];

        enter(async, ['Company']);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: true);
        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'paine, iaurt',
          silent: true,
        );
        expectNothingElse();
        expect(
          notifications.screen,
          unorderedEquals(['Company: Posibil: lapte', 'Grocery: Posibil: paine, iaurt']),
        );
      });
    });

    test('keeps its product when a farther shop is entered', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.004, ['lapte', 'iaurt']);
        nearby = ['Company'];
        enter(async, ['Company']);
        now = now.add(const Duration(minutes: 30));
        nearby = ['Company', 'Grocery'];
        enter(async, ['Grocery']);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(CategoryStyle.food, 'Grocery', 'iaurt', silent: false);
        expectNothingElse();
      });
    });

    test('products added together near both shops make one sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);
        nearby = ['Company', 'Grocery'];

        update(async);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(CategoryStyle.food, 'Grocery', 'iaurt', silent: true);
        expectNothingElse();
      });
    });

    test('found together with a new product makes one sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 1));
        addShop('Grocery', 0.002, ['paine', 'lapte', 'iaurt']);
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Grocery', 'Company'];

        updates.add(null);
        enter(async, ['Company']);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'paine, iaurt',
          silent: true,
        );
        expectNothingElse();
      });
    });

    test('an older product of another group does not add a sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine']);
        addShop('Company', 0.001, ['baterie']);
        nearby = ['Grocery', 'Company'];
        update(async);
        notifications.shown.clear();
        addShop('Grocery', 0.002, ['paine', 'lapte', 'iaurt']);
        addShop('Company', 0.001, ['baterie', 'lapte']);

        update(async);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'paine, iaurt',
          silent: true,
        );
        expectNothingElse();
      });
    });

    test('a new product of another group still makes its own sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['paine', 'lapte', 'iaurt']);
        nearby = ['Company', 'Grocery'];

        update(async);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'paine, iaurt',
          silent: false,
        );
        expectNothingElse();
      });
    });

    test('the sound is on a notification that stays on screen', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte', 'unt']);
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Company', 'Grocery'];

        updates.add(null);
        enter(async, ['Grocery']);

        expect(notifications.shown, unorderedEquals(notifications.onScreen.values));
        verifyShown(
          CategoryStyle.food,
          'Company',
          'lapte, unt',
          silent: false,
        );
        verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
        expectNothingElse();
      });
    });

    test('a new product changes only the notification of its shop', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);
        nearby = ['Grocery', 'Company'];
        update(async);
        notifications.shown.clear();
        addShop('Grocery', 0.002, ['lapte', 'iaurt', 'unt']);

        update(async);

        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'iaurt, unt',
          silent: false,
        );
        expectNothingElse();
        expect(
          notifications.screen,
          unorderedEquals(['Company: Posibil: lapte', 'Grocery: Posibil: iaurt, unt']),
        );
      });
    });

    test('its notification goes away when one closer shop has everything', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.002, ['lapte']);
        addShop('Grocery', 0.003, ['lapte', 'iaurt']);
        nearby = ['Company', 'Grocery'];
        enter(async, ['Company', 'Grocery']);
        addShop('Next grocery', 0.001, ['lapte', 'iaurt']);
        nearby = ['Company', 'Grocery', 'Next grocery'];

        enter(async, ['Next grocery']);

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Next grocery: Posibil: lapte, iaurt']);
      });
    });

    test('takes only its products from a shop left behind', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        nearby = [];
        leave(async, 'Grocery');
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Company'];

        enter(async, ['Company']);

        expect(
          notifications.screen,
          unorderedEquals(['Company: Posibil: lapte', 'Grocery: Posibil: iaurt']),
        );
      });
    });

    test('does not hide a shop left behind that has other products of the category', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['paine', 'iaurt']);
        nearby = ['Company'];
        enter(async, ['Company']);
        nearby = [];
        leave(async, 'Company');
        nearby = ['Grocery'];

        enter(async, ['Grocery']);

        expect(
          notifications.screen,
          unorderedEquals(['Company: Posibil: lapte', 'Grocery: Posibil: paine, iaurt']),
        );
      });
    });

    test('found for a product just added sounds even in the pause of the category', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 5));
        addShop('Company', 0.001, ['iaurt']);
        nearby = ['Grocery', 'Company'];

        updates.add(null);
        enter(async, ['Company']);

        verifyShown(CategoryStyle.food, 'Company', 'iaurt', silent: false);
        expectNothingElse();
      });
    });

    test('with a product known from before keeps the pause of the category', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        addShop('Company', 0.001, ['iaurt']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 5));
        nearby = ['Grocery', 'Company'];

        enter(async, ['Company']);

        verifyShown(CategoryStyle.food, 'Company', 'iaurt', silent: true);
        expectNothingElse();
      });
    });

    test('gives its product back when the user leaves it', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);
        nearby = ['Company', 'Grocery'];
        enter(async, ['Company', 'Grocery']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 5));
        nearby = ['Grocery'];

        leave(async, 'Company');

        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'lapte, iaurt',
          silent: true,
        );
        expectNothingElse();
        expect(notifications.screen, ['Grocery: Posibil: lapte, iaurt']);
      });
    });
  });

  group('the notifications on screen', () {
    test('a closed one does not come back with the products another shop did not take', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.dismiss('Grocery');
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Grocery', 'Company'];

        enter(async, ['Company']);
        update(async);

        expect(notifications.screen, ['Company: Posibil: lapte']);
      });
    });

    test('a closed product stays closed when its shop takes another product', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Bakery', 0.001, ['paine']);
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Bakery', 'Grocery'];
        enter(async, ['Bakery', 'Grocery']);
        expect(notifications.screen, hasLength(2));
        notifications.dismiss('Grocery');
        moveTo(44.453);

        update(async);

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Grocery: Posibil: paine']);
      });
    });

    test('a product with another category moves to the other notification of its shop', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Mixed', 0.001, ['paine', 'lapte']);
        nearby = ['Mixed'];
        enter(async, ['Mixed']);
        when(productRepository.resolveCategories(any)).thenAnswer(
          (_) async => {
            ...categories,
            'lapte': const ProductCategory(id: 'hg-10', shopGroup: 'hg-10'),
          },
        );

        update(async);
        update(async);

        expect(notifications.shown.last.silent, isTrue);
        expect(
          notifications.screen,
          unorderedEquals(['Mixed: Posibil: paine', 'Mixed: Posibil: lapte']),
        );

        when(productRepository.resolveCategories(any)).thenAnswer((_) async => categories);
        update(async);
        expect(notifications.screen, ['Mixed: Posibil: paine, lapte']);
      });
    });

    test('a closed one stays closed when a search misses its shop', () {
      fakeAsync((async) {
        service.initialize();
        addShop('First', 0.001, ['paine']);
        addShop('Second', 0.002, ['paine']);
        nearby = ['First', 'Second'];
        enter(async, ['First', 'Second']);
        notifications.dismiss('First');
        now = now.add(const Duration(minutes: 30));
        geofences.remove('First');
        nearby = ['Second'];

        update(async);

        expect(notifications.screen, isEmpty);
      });
    });

    test('a snoozed one is kept when it comes back', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        final snoozed = Map.of(notifications.onScreen);
        notifications.onScreen.clear();
        update(async);
        expect(notifications.screen, isEmpty);

        notifications.onScreen.addAll(snoozed);
        addShop('Grocery', 0.002, ['lapte']);
        update(async);

        expect(notifications.screen, ['Grocery: Posibil: lapte']);
      });
    });

    test('a snoozed one does not repeat a product another shop took', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        final snoozed = Map.of(notifications.onScreen);
        notifications.onScreen.clear();
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Grocery', 'Company'];
        enter(async, ['Company']);

        notifications.onScreen.addAll(snoozed);
        update(async);

        expect(notifications.screen, ['Company: Posibil: lapte']);
      });
    });

    test('the sound of a new product does not pause the category of a closed one', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.003, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.dismiss('Grocery');
        now = now.add(const Duration(minutes: 19));
        addShop('Grocery', 0.003, ['lapte', 'paine']);
        update(async);
        expect(notifications.screen, ['Grocery: Posibil: paine']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 6));
        addShop('Company', 0.001, ['lapte']);
        nearby = ['Grocery', 'Company'];

        enter(async, ['Company']);

        verifyShown(CategoryStyle.food, 'Company', 'lapte', silent: false);
        expectNothingElse();
      });
    });

    test('a closed one stays closed when only the stock changes', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.dismiss('Grocery');
        geofences['Grocery'] = geofences['Grocery']!.copyWith(
          availability: const {'lapte': StockState.inStock},
        );

        update(async);

        expect(notifications.screen, isEmpty);
      });
    });

    test('one still open shows the new stock, without sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 30));
        geofences['Grocery'] = geofences['Grocery']!.copyWith(
          availability: const {'lapte': StockState.inStock},
        );

        update(async);
        update(async);

        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'lapte',
          silent: true,
          body: 'Lapte în stoc',
        );
        expectNothingElse();
      });
    });

    test('a deleted product leaves the notification', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        addShop('Grocery', 0.002, ['lapte']);

        update(async);

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Grocery: Posibil: lapte']);
      });
    });

    test('the one of a shop left behind stays until another shop has its products', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        nearby = [];
        leave(async, 'Grocery');
        expect(notifications.screen, ['Grocery: Posibil: lapte']);

        addShop('Next grocery', 0.003, ['lapte']);
        nearby = ['Next grocery'];
        enter(async, ['Next grocery']);

        expect(notifications.screen, ['Next grocery: Posibil: lapte']);
      });
    });

    test('stays when a search does not find its shop, and does not sound again', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();
        listedNames = ['lapte'];
        final grocery = geofences.remove('Grocery')!;
        nearby = [];
        update(async);
        expect(notifications.screen, ['Grocery: Posibil: lapte']);

        geofences['Grocery'] = grocery;
        nearby = ['Grocery'];
        update(async);

        expect(notifications.screen, ['Grocery: Posibil: lapte']);
        expectNothingElse();
      });
    });

    test('the one of a shop left behind loses only the deleted product', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        geofences.clear();
        nearby = [];
        listedNames = ['lapte'];

        leave(async, 'Grocery');

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Grocery: Posibil: lapte']);

        listedNames = [];
        update(async);
        expect(notifications.screen, isEmpty);
      });
    });

    test('the one of a shop left behind shows its new stock', () {
      fakeAsync((async) {
        service.initialize();
        geofences['Corner'] = ShopLocation(
          name: 'Corner',
          latitude: 44.451,
          longitude: 26.07,
          products: ['lapte'],
          availability: const {'lapte': StockState.inStock},
        );
        nearby = ['Corner'];
        enter(async, ['Corner']);
        nearby = [];
        leave(async, 'Corner');
        geofences['Corner'] = geofences['Corner']!.copyWith(
          availability: const {'lapte': StockState.soldHere},
        );

        update(async);

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Corner: Lapte vândut aici']);
      });
    });

    test('the one of a shop left behind survives a restart', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.002, ['lapte']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        nearby = [];
        leave(async, 'Grocery');
        service.dispose();

        service = createService()..initialize();
        update(async);

        expect(notifications.screen, ['Grocery: Posibil: lapte']);
      });
    });

    test('the pause of a category survives a restart', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Close', 0.001, ['paine']);
        addShop('Far', 0.004, ['paine']);
        nearby = ['Close', 'Far'];
        enter(async, ['Close', 'Far']);
        service.dispose();
        now = now.add(const Duration(minutes: 3));
        service = createService()..initialize();
        update(async);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 2));
        nearby = ['Far'];

        leave(async, 'Close');

        verifyShown(CategoryStyle.food, 'Far', 'paine', silent: true);
        expectNothingElse();
      });
    });

    test('the ones from before a restart do not repeat a product', () {
      fakeAsync((async) {
        service.initialize();
        when(productRepository.resolveCategories(any)).thenAnswer(
          (_) async => {
            ...categories,
            'iaurt': const ProductCategory(id: 'fb-2-6-8', shopGroup: 'fb-2-6'),
          },
        );
        addShop('Company', 0.001, ['lapte']);
        addShop('Grocery', 0.002, ['lapte', 'iaurt']);
        nearby = ['Company', 'Grocery'];
        enter(async, ['Company', 'Grocery']);
        expect(notifications.screen, hasLength(2));
        service.dispose();

        service = createService()..initialize();
        nearby = ['Grocery'];
        update(async);

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Grocery: Posibil: lapte, iaurt']);
      });
    });

    test('count as open when the phone cannot say which ones are', () {
      fakeAsync((async) {
        notifications.canReadScreen = false;
        service.initialize();
        addShop('Grocery', 0.002, ['paine', 'lapte']);
        addShop('Bakery', 0.001, ['paine']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        nearby = ['Grocery', 'Bakery'];

        enter(async, ['Bakery']);

        expect(
          notifications.screen,
          unorderedEquals(['Bakery: Posibil: paine', 'Grocery: Posibil: lapte']),
        );
      });
    });
  });

  group('when the user prefers a shop with the product in stock', () {
    void addStocked(String name, double offset) {
      addShop(name, offset, ['lapte']);
      geofences[name] = geofences[name]!.copyWith(
        availability: const {'lapte': StockState.inStock},
      );
    }

    test('it is announced even if another shop is closer', () {
      fakeAsync((async) {
        settingsService.chooseShopPreference(ShopPreference.inStock);
        service.initialize();
        addShop('Close', 0.002, ['lapte']);
        nearby = ['Close'];
        enter(async, ['Close']);
        now = now.add(const Duration(minutes: 30));
        addStocked('Stocked', 0.004);
        nearby = ['Close', 'Stocked'];
        enter(async, ['Stocked']);
        addShop('Closer', 0.001, ['lapte']);
        nearby = ['Close', 'Stocked', 'Closer'];
        enter(async, ['Closer']);

        verifyShown(CategoryStyle.food, 'Close', 'lapte', silent: false);
        verifyShown(
          CategoryStyle.food,
          'Stocked',
          'lapte',
          silent: false,
          body: 'Lapte în stoc',
        );
        expectNothingElse();
        expect(notifications.screen, ['Stocked: Lapte în stoc']);
      });
    });

    test('the products of a chosen chain can be at two branches', () {
      fakeAsync((async) {
        settingsService.chooseShopPreference(ShopPreference.inStock);
        service.initialize();
        for (final (name, latitude, milk) in [
          ('Mega Nord', 44.451, StockState.soldHere),
          ('Mega Sud', 44.453, StockState.inStock),
        ]) {
          geofences[name] = ShopLocation(
            shopId: name,
            name: name,
            latitude: latitude,
            longitude: 26.07,
            products: ['lapte', 'paine'],
            chainProducts: ['lapte', 'paine'],
            chainId: 'mega',
            availability: {'lapte': milk, 'paine': StockState.soldHere},
          );
        }
        nearby = ['Mega Nord', 'Mega Sud'];

        enter(async, ['Mega Nord', 'Mega Sud']);

        expect(notifications.shown.where((notification) => !notification.silent), hasLength(1));
        expect(
          notifications.screen,
          unorderedEquals([
            'Mega Sud · ales de tine: Lapte în stoc',
            'Mega Nord · ales de tine: Paine vândut aici',
          ]),
        );
      });
    });

    test('changing the setting moves the open notification, without sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Close', 0.002, ['lapte']);
        addStocked('Stocked', 0.004);
        nearby = ['Close', 'Stocked'];
        enter(async, ['Close', 'Stocked']);
        expect(notifications.screen, ['Close: Posibil: lapte']);
        now = now.add(const Duration(minutes: 30));

        settingsService.chooseShopPreference(ShopPreference.inStock);
        async.elapse(const Duration(seconds: 6));

        expect(notifications.shown.last.silent, isTrue);
        expect(notifications.screen, ['Stocked: Lapte în stoc']);
      });
    });
  });

  group('between two shops with the same product', () {
    test('a farther shop just entered changes nothing', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Close', 0.001, ['paine']);
        addShop('Far', 0.004, ['paine']);
        nearby = ['Close'];
        enter(async, ['Close']);
        now = now.add(const Duration(minutes: 30));
        nearby = ['Close', 'Far'];

        enter(async, ['Far']);

        verifyShown(CategoryStyle.food, 'Close', 'paine', silent: false);
        expectNothingElse();
      });
    });

    test('leaving the announced one announces the other, with sound after 20 minutes', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Close', 0.001, ['paine']);
        addShop('Far', 0.004, ['paine']);
        nearby = ['Close', 'Far'];
        enter(async, ['Close', 'Far']);
        now = now.add(const Duration(minutes: 30));
        nearby = ['Far'];

        leave(async, 'Close');

        verifyShown(CategoryStyle.food, 'Close', 'paine', silent: false);
        verifyShown(CategoryStyle.food, 'Far', 'paine', silent: false);
        expectNothingElse();
      });
    });

    test('a changed order updates the open notification without sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('First', 0.001, ['paine']);
        addShop('Second', 0.002, ['paine']);
        nearby = ['First', 'Second'];
        enter(async, ['First', 'Second']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 30));
        moveTo(44.453);

        update(async);

        verifyShown(CategoryStyle.food, 'Second', 'paine', silent: true);
        expectNothingElse();

        notifications.dismiss('Second');
        moveTo(44.45);
        update(async);
        expect(notifications.screen, isEmpty);
      });
    });

    test('one wrong position does not make a sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('First', 0.001, ['paine']);
        addShop('Second', 0.002, ['paine']);
        nearby = ['First', 'Second'];
        enter(async, ['First', 'Second']);
        notifications.shown.clear();
        now = now.add(const Duration(minutes: 30));

        nearby = ['Second'];
        update(async);
        nearby = ['First', 'Second'];
        update(async);

        expect(notifications.shown.map((notification) => notification.silent), [true, true]);
        expect(notifications.screen, ['First: Posibil: paine']);
      });
    });

    test('a chosen chain shows the stock of its closest branch', () {
      fakeAsync((async) {
        service.initialize();
        ShopLocation branch(String id, double latitude, StockState state) => ShopLocation(
          shopId: id,
          name: 'Mega Image',
          latitude: latitude,
          longitude: 26.07,
          products: ['lapte'],
          chainProducts: ['lapte'],
          chainId: 'mega',
          availability: {'lapte': state},
        );
        geofences['A'] = branch('a', 44.451, StockState.inStock);
        geofences['B'] = branch('b', 44.452, StockState.inStock);
        nearby = ['A', 'B'];
        enter(async, ['A', 'B']);
        moveTo(44.453);
        update(async);
        nearby = [];
        leave(async, 'A');
        leave(async, 'B');
        geofences['A'] = branch('a', 44.451, StockState.soldHere);

        update(async);

        expect(notifications.screen, ['Mega Image · ales de tine: Lapte în stoc']);
      });
    });

    test('coming back to a shop announces it again', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.001, ['paine']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        nearby = [];
        leave(async, 'Grocery');
        now = now.add(const Duration(minutes: 30));
        nearby = ['Grocery'];

        enter(async, ['Grocery']);

        verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
        verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
        expectNothingElse();
      });
    });
  });

  test('the chosen shop has its own notification', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      geofences['Chosen'] = ShopLocation(
        shopId: 'osm:node:1',
        name: 'Chosen',
        latitude: 44.452,
        longitude: 26.07,
        products: ['lapte'],
        targetProducts: ['lapte'],
        availability: const {'lapte': StockState.notSold},
      );

      enter(async, ['Grocery', 'Chosen']);

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      verifyShown(
        CategoryStyle.food,
        'Chosen',
        'lapte',
        silent: false,
        key: 'target:osm:node:1',
        title: 'Chosen · ales de tine',
        body: 'Lapte nu se vinde aici',
      );
      expectNothingElse();
    });
  });

  test('a chosen chain has one notification, for its closest shop', () {
    fakeAsync((async) {
      service.initialize();
      for (final (name, latitude) in [('Lidl Nord', 44.453), ('Lidl Sud', 44.451)]) {
        geofences[name] = ShopLocation(
          name: name,
          latitude: latitude,
          longitude: 26.07,
          products: ['lapte', 'paine'],
          chainProducts: ['lapte', 'paine'],
          chainId: 'lidl',
        );
      }

      enter(async, ['Lidl Nord', 'Lidl Sud']);

      verifyShown(
        CategoryStyle.food,
        'Lidl Sud',
        'lapte, paine',
        silent: false,
        key: 'chain:lidl|${geofences['Lidl Sud']!.key}',
        title: 'Lidl Sud · ales de tine',
      );
      expectNothingElse();
    });
  });

  group('when the user is already near the shops', () {
    test('a new product is announced once, with sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.001, ['paine']);
        enter(async, ['Grocery']);
        nearby = ['Grocery'];
        update(async);
        verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
        expectNothingElse();

        addShop('Grocery', 0.001, ['paine', 'lapte']);
        now = now.add(const Duration(minutes: 1));
        update(async);
        update(async);

        verifyShown(
          CategoryStyle.food,
          'Grocery',
          'paine, lapte',
          silent: false,
        );
      });
    });

    test('choosing the shop for a product is announced', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.001, ['paine']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        notifications.shown.clear();

        geofences['Grocery'] = geofences['Grocery']!.copyWith(
          shopId: 'osm:node:1',
          targetProducts: ['paine'],
        );
        update(async);

        expect(notifications.shown.single.silent, isFalse);
        expect(notifications.screen, ['Grocery · ales de tine: Posibil: paine']);
      });
    });

    test('a product removed and added again is announced again', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.001, ['paine']);
        nearby = ['Grocery'];
        update(async);
        final grocery = geofences.remove('Grocery')!;
        nearby = [];
        update(async);
        expect(notifications.screen, isEmpty);
        geofences['Grocery'] = grocery;
        nearby = ['Grocery'];
        update(async);

        expect(notifications.shown.map((notification) => notification.silent), [false, false]);
      });
    });

    test('a restart shows the notifications again without sound', () {
      fakeAsync((async) {
        service.initialize();
        addShop('Grocery', 0.001, ['paine']);
        nearby = ['Grocery'];
        enter(async, ['Grocery']);
        service.dispose();
        notifications.shown.clear();

        service = createService()..initialize();
        addShop('Electronics', 0.002, ['baterie']);
        nearby = ['Grocery', 'Electronics'];
        update(async);
        update(async);

        verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: true);
        verifyShown(CategoryStyle.electronics, 'Electronics', 'baterie', silent: false);
        expectNothingElse();
      });
    });
  });

  test('shop groups have different, stable notification ids', () {
    final ids = ['fb', 'fb-2-1', 'fb-2-6', 'fb-1-3', 'el', 'ha', 'hb-1-16', 'unknown']
        .map(NotificationDecisionService.notificationIdFor)
        .toSet();

    expect(ids, hasLength(8));
    expect(NotificationDecisionService.notificationIdFor('fb'), 9987);
  });

  test('leaving the shop before the delay ends cancels the notification', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);

      events.add(AppGeofenceEvent(identifier: 'Grocery', action: GeofenceAction.enter));
      events.add(AppGeofenceEvent(identifier: 'Grocery', action: GeofenceAction.exit));
      async.flushMicrotasks();
      async.elapse(const Duration(seconds: 6));

      expectNothingElse();
    });
  });

  test('sends nothing without a location', () {
    fakeAsync((async) {
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);

      enter(async, ['Grocery']);

      expectNothingElse();
    });
  });

  test('a shop entered while the position is unknown is announced later', () {
    fakeAsync((async) {
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      enter(async, ['Grocery']);
      moveTo(44.45);

      update(async);

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      expectNothingElse();
    });
  });

  test('a shop left while the position is read is not announced', () {
    fakeAsync((async) {
      final slowLocation = Completer<AppLocation?>();
      when(locationService.getCurrentLocation()).thenAnswer((_) => slowLocation.future);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      enter(async, ['Grocery']);
      moveTo(44.45);
      leave(async, 'Grocery');

      slowLocation.complete(null);
      async.elapse(const Duration(seconds: 6));
      update(async);

      expectNothingElse();
    });
  });

  test('a shop forgotten while the position was unknown is not announced later', () {
    fakeAsync((async) {
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      enter(async, ['Grocery']);
      inside.clear();
      moveTo(44.45);

      update(async);

      expectNothingElse();
    });
  });

  test('shops entered one after another do not delay the notification', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      inside.add('Grocery');
      events.add(AppGeofenceEvent(identifier: 'Grocery', action: GeofenceAction.enter));

      for (var second = 0; second < 6; second += 2) {
        async.elapse(const Duration(seconds: 2));
        events.add(AppGeofenceEvent(identifier: 'Passed $second', action: GeofenceAction.exit));
      }

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      expectNothingElse();
    });
  });

  test('uses the last known position when a new one cannot be read', () {
    fakeAsync((async) {
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      when(locationService.userLocation).thenReturn(
        const AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: false),
      );
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);

      enter(async, ['Grocery']);

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
    });
  });

  test('a product deleted without any position or shop leaves the notification', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine', 'lapte']);
      nearby = ['Grocery'];
      enter(async, ['Grocery']);
      service.dispose();
      service = createService()..initialize();
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      geofences.clear();
      nearby = [];
      listedNames = ['paine'];

      final listChanged = verify(productProvider.addListener(captureAny)).captured.last;
      (listChanged as VoidCallback)();
      async.elapse(const Duration(seconds: 6));

      expect(notifications.shown.last.silent, isTrue);
      expect(notifications.screen, ['Grocery: Posibil: paine']);
    });
  });

  test('waits for all the shops of a search', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Company', 0.001, ['paine']);
      nearby = ['Company'];
      enter(async, ['Company']);
      notifications.shown.clear();
      addShop('Far shop', 0.01, ['baterie']);
      when(geofenceService.isUpdating).thenReturn(true);
      update(async);
      addShop('Company', 0.001, ['paine', 'baterie']);
      when(geofenceService.isUpdating).thenReturn(false);

      update(async);

      verifyShown(CategoryStyle.electronics, 'Company', 'baterie', silent: false);
      expectNothingElse();
    });
  });

  test('nothing changes before the list is read', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      nearby = ['Grocery'];
      enter(async, ['Grocery']);
      notifications.shown.clear();
      when(productProvider.isInitialized).thenReturn(false);
      listedNames = [];

      update(async);

      expect(notifications.screen, ['Grocery: Posibil: paine']);
      expectNothingElse();
    });
  });

  test('switching the list while the shops are read keeps the notifications', () {
    fakeAsync((async) {
      final slowCategories = Completer<Map<String, ProductCategory>>();
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      nearby = ['Grocery'];
      enter(async, ['Grocery']);
      when(productRepository.resolveCategories(any)).thenAnswer((_) => slowCategories.future);
      update(async);
      listedNames = [];
      when(productProvider.isInitialized).thenReturn(false);

      slowCategories.complete(categories);
      async.flushMicrotasks();

      expect(notifications.screen, ['Grocery: Posibil: paine']);
    });
  });

  test('two changes close together are handled one after the other', () {
    fakeAsync((async) {
      final slowCategories = Completer<Map<String, ProductCategory>>();
      service.initialize();
      addShop('Bakery', 0.002, ['paine', 'baterie']);
      nearby = ['Bakery'];
      enter(async, ['Bakery']);
      when(productRepository.resolveCategories(any)).thenAnswer((_) => slowCategories.future);
      addShop('Grocery', 0.001, ['paine']);
      nearby = ['Bakery', 'Grocery'];
      enter(async, ['Grocery']);
      when(productRepository.resolveCategories(any)).thenAnswer((_) async => categories);
      addShop('Electronics', 0.0005, ['baterie']);
      nearby = ['Bakery', 'Grocery', 'Electronics'];
      enter(async, ['Electronics']);
      expect(notifications.screen, hasLength(2));

      slowCategories.complete(categories);
      async.flushMicrotasks();

      expect(
        notifications.screen,
        unorderedEquals(['Grocery: Posibil: paine', 'Electronics: Posibil: baterie']),
      );
    });
  });

  test('keeps a shop entered while the previous group is being processed', () {
    fakeAsync((async) {
      final slowLocation = Completer<AppLocation?>();
      when(locationService.getCurrentLocation()).thenAnswer((_) => slowLocation.future);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      addShop('Electronics', 0.001, ['baterie']);

      enter(async, ['Grocery']);
      inside.add('Electronics');
      events.add(AppGeofenceEvent(identifier: 'Electronics', action: GeofenceAction.enter));
      async.flushMicrotasks();
      slowLocation.complete(
        AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: true),
      );
      async.elapse(const Duration(seconds: 6));

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Electronics', 'baterie', silent: false);
    });
  });
}
