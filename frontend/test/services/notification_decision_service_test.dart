import 'dart:async';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/category_style.dart';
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
    'paine': 'supermarket',
    'baterie': 'electronics_store',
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
        silent: anyNamed('silent'),
        payload: anyNamed('payload'),
      ),
    ).thenAnswer((_) async {});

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

  void verifyShown(CategoryStyle style, String shop, String products, {required bool silent}) {
    verify(
      notificationService.showNotification(
        id: style.notificationId,
        title: 'Buy Beacon reminder',
        body: 'You are near $shop which might have $products',
        color: style.notificationColor,
        silent: silent,
        payload: shop,
      ),
    ).called(1);
  }

  test('sends one notification per category, for its closest shop', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Far grocery', 0.003, ['paine']);
      addShop('Near grocery', 0.001, ['paine']);
      addShop('Electronics', 0.004, ['baterie']);

      enter(async, ['Far grocery', 'Near grocery', 'Electronics']);

      verifyShown(CategoryStyle.supermarket, 'Near grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronicsStore, 'Electronics', 'baterie', silent: false);
      verifyNoMoreInteractions(notificationService);
    });
  });

  test('a shop closest for several categories gets one notification for each', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Mixed', 0.001, ['paine', 'baterie']);

      enter(async, ['Mixed']);

      verifyShown(CategoryStyle.supermarket, 'Mixed', 'paine', silent: false);
      verifyShown(CategoryStyle.electronicsStore, 'Mixed', 'baterie', silent: false);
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

      verifyShown(CategoryStyle.supermarket, 'First', 'paine', silent: false);
      verifyShown(CategoryStyle.supermarket, 'Second', 'paine', silent: true);
      verifyShown(CategoryStyle.supermarket, 'Third', 'paine', silent: false);
    });
  });

  test('the pause of one category does not silence another', () {
    fakeAsync((async) {
      service.initialize();
      addShop('Grocery', 0.001, ['paine']);
      addShop('Electronics', 0.001, ['baterie']);

      enter(async, ['Grocery']);
      now = now.add(const Duration(minutes: 5));
      enter(async, ['Electronics']);

      verifyShown(CategoryStyle.electronicsStore, 'Electronics', 'baterie', silent: false);
    });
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

      verifyShown(CategoryStyle.supermarket, 'Grocery', 'paine', silent: false);
      verifyShown(CategoryStyle.electronicsStore, 'Electronics', 'baterie', silent: false);
    });
  });
}
