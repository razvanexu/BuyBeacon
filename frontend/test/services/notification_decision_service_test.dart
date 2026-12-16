import 'dart:async';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/notification_decision_service.dart';
import 'package:buy_beacon/services/notification_service.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';

import 'notification_decision_service_test.mocks.dart';

@GenerateMocks([GeofenceService, NotificationService, LocationService, ProductRepository])
void main() {
  const categories = {
    'paine': ProductCategory(id: 'fb-2-1-3', shopGroup: 'fb-2-1'),
    'lapte': ProductCategory(id: 'fb-2-6-9', shopGroup: 'fb-2-6'),
    'baterie': ProductCategory(id: 'el-1', shopGroup: 'el'),
  };

  late MockGeofenceService geofenceService;
  late MockNotificationService notificationService;
  late MockLocationService locationService;
  late MockProductRepository productRepository;
  late StreamController<AppGeofenceEvent> events;
  late Map<String, ShopLocation> geofences;
  late NotificationDecisionService service;
  late DateTime now;

  setUp(() {
    geofenceService = MockGeofenceService();
    notificationService = MockNotificationService();
    locationService = MockLocationService();
    productRepository = MockProductRepository();
    events = StreamController<AppGeofenceEvent>.broadcast();
    geofences = {};
    now = DateTime(2026, 12, 13, 10);

    when(geofenceService.onGeofenceEvent).thenAnswer((_) => events.stream);
    when(geofenceService.geofenceData).thenAnswer((_) => geofences);
    when(locationService.getCurrentLocation()).thenAnswer(
      (_) async => AppLocation(latitude: 44.45, longitude: 26.07, accuracy: 5, isMoving: true),
    );
    when(productRepository.resolveCategories(any)).thenAnswer((_) async => categories);
    when(
      notificationService.showNotification(
        id: anyNamed('id'),
        title: anyNamed('title'),
        body: anyNamed('body'),
        color: anyNamed('color'),
        icon: anyNamed('icon'),
        silent: anyNamed('silent'),
        payload: anyNamed('payload'),
      ),
    ).thenAnswer((_) async {});
    when(notificationService.cancelNotification(any)).thenAnswer((_) async {});

    service = NotificationDecisionService(
      geofenceService: geofenceService,
      notificationService: notificationService,
      locationService: locationService,
      productRepository: productRepository,
      clock: () => now,
    );
  });

  tearDown(() {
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
  }

  void enter(FakeAsync async, List<String> names) {
    for (final name in names) {
      events.add(AppGeofenceEvent(identifier: name, action: GeofenceAction.enter));
    }
    async.flushMicrotasks();
    async.elapse(const Duration(seconds: 6));
  }

  void verifyShown(
    CategoryStyle style,
    String shop,
    String products, {
    required bool silent,
    String? group,
  }) {
    final shopGroup = group ?? categories[products]!.shopGroup!;
    verify(
      notificationService.showNotification(
        id: NotificationDecisionService.notificationIdFor(shopGroup),
        title: 'BuyBeacon',
        body: 'Ești lângă $shop. S-ar putea să găsești: $products',
        color: style.notificationColor,
        icon: style.notificationIcon,
        silent: silent,
        payload: shop,
      ),
    ).called(1);
  }

  test('sends one notification per shop group, for its closest shop', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Far grocery', 0.003, ['paine']);
      addShop('Near grocery', 0.001, ['paine']);
      addShop('Electronics', 0.004, ['baterie']);

      enter(async, ['Far grocery', 'Near grocery', 'Electronics']);

      verifyShown(CategoryStyle.food, 'Near grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Electronics', 'baterie', silent: false);
      verifyNoMoreInteractions(notificationService);
    });
  });

  test('a shop closest for several categories gets one notification for each', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Mixed', 0.001, ['paine', 'baterie']);

      enter(async, ['Mixed']);

      verifyShown(CategoryStyle.food, 'Mixed', 'paine', silent: false);
      verifyShown(CategoryStyle.electronics, 'Mixed', 'baterie', silent: false);
      verifyNoMoreInteractions(notificationService);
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
        group: 'fb-2-1',
      );
      verify(
        notificationService.cancelNotification(
          NotificationDecisionService.notificationIdFor('fb-2-6'),
        ),
      ).called(1);
      verifyNoMoreInteractions(notificationService);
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
      verifyShown(CategoryStyle.food, 'Grocery', products, silent: false, group: 'fb-2-1');
      verifyShown(CategoryStyle.food, 'Grocery', products, silent: true, group: 'fb-2-1');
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
      );

      enter(async, ['Grocery', 'Chosen']);

      verifyShown(CategoryStyle.food, 'Grocery', 'paine', silent: false);
      verify(
        notificationService.showNotification(
          id: NotificationDecisionService.notificationIdFor('target:osm:node:1'),
          title: 'BuyBeacon',
          body: 'Ești lângă Chosen, magazinul ales pentru: lapte',
          color: CategoryStyle.food.notificationColor,
          icon: CategoryStyle.food.notificationIcon,
          silent: false,
          payload: 'Chosen',
        ),
      ).called(1);
      verifyNoMoreInteractions(notificationService);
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

      verifyZeroInteractions(notificationService);
    });
  });

  test('sends nothing without a location', () {
    fakeAsync((async) {
      when(locationService.getCurrentLocation()).thenAnswer((_) async => null);
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);

      enter(async, ['Grocery']);

      verifyZeroInteractions(notificationService);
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
