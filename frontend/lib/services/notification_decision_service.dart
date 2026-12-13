import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

import '../utils/closest_shops.dart';
import 'location_service.dart';
import 'notification_service.dart';

class NotificationDecisionService {
  final GeofenceService _geofenceService;
  final NotificationService _notificationService;
  final LocationService _locationService;
  final ProductRepository _productRepository;
  final DateTime Function() _clock;

  StreamSubscription? _geofenceSubscription;
  Timer? _notificationDebouncetimer;
  final Set<String> _pendingNotificationGeofences = {};
  final duration = Duration(seconds: 5);

  static const Duration _alertPause = Duration(minutes: 20);
  final Map<String, DateTime> _lastAlertAt = {};

  NotificationDecisionService({
    required GeofenceService geofenceService,
    required NotificationService notificationService,
    required LocationService locationService,
    required ProductRepository productRepository,
    DateTime Function() clock = DateTime.now,
  }) : _geofenceService = geofenceService,
       _notificationService = notificationService,
       _locationService = locationService,
       _productRepository = productRepository,
       _clock = clock;

  void initialize() {
    log(
      '[NotificationDecisionService] Initializing...',
      name: 'NotificationDecisionService',
    );
    _geofenceSubscription = _geofenceService.onGeofenceEvent.listen(
      _onGeofenceEvent,
    );
  }

  void dispose() {
    log(
      '[NotificationDecisionService] Disposing...',
      name: 'NotificationDecisionService',
    );
    _geofenceSubscription?.cancel();
    _notificationDebouncetimer?.cancel();
  }

  void _onGeofenceEvent(AppGeofenceEvent event) {
    if (event.action == GeofenceAction.enter) {
      _pendingNotificationGeofences.add(event.identifier);
      _notificationDebouncetimer?.cancel();
      _notificationDebouncetimer = Timer(
        duration,
        _processPendingNotifications,
      );
      log(
        '[NotificationDecisionService] Added ${event.identifier} to pending and started 15s timer.',
        name: 'NotificationDecisionService',
      );
    } else if (event.action == GeofenceAction.exit) {
      _pendingNotificationGeofences.remove(event.identifier);
    }
  }

  Future<void> _processPendingNotifications() async {
    log(
      '[NotificationDecisionService] Debounce timer fired. Processing ${_pendingNotificationGeofences.length} pending geofences.',
      name: 'NotificationDecisionService',
    );
    if (_pendingNotificationGeofences.isEmpty) return;

    final identifiers = _pendingNotificationGeofences.toSet();
    _pendingNotificationGeofences.clear();

    final currentLocation = await _locationService.getCurrentLocation();
    if (currentLocation == null) {
      log(
        '[NotificationDecisionService] Could not get current location. Aborting notification.',
        name: 'NotificationDecisionService',
      );
      return;
    }

    final shops = identifiers
        .map((identifier) => _geofenceService.geofenceData[identifier])
        .whereType<ShopLocation>()
        .toList();
    final productCategories = await _productRepository.resolveCategories(
      shops.expand((shop) => shop.products).toSet().toList(),
    );
    final closestShops = closestShopByCategory(
      shops: shops,
      productCategories: productCategories,
      userPosition: LatLng(currentLocation.latitude, currentLocation.longitude),
    );

    log(
      '[NotificationDecisionService] Closest shops found for ${closestShops.length} categories.',
      name: 'NotificationDecisionService',
    );
    for (final MapEntry(key: category, value: shop) in closestShops.entries) {
      final products = shop.products.where(
        (product) => productCategories[product] == category,
      );
      _notify(category, shop, products);
    }
  }

  void _notify(String category, ShopLocation shop, Iterable<String> products) {
    final style = CategoryStyle.fromCode(category);
    final now = _clock();
    final lastAlert = _lastAlertAt[category];
    final silent = lastAlert != null && now.difference(lastAlert) < _alertPause;
    if (!silent) {
      _lastAlertAt[category] = now;
    }

    _notificationService.showNotification(
      id: style.notificationId,
      title: 'Buy Beacon reminder',
      body: 'You are near ${shop.name} which might have ${products.join(', ')}',
      color: style.notificationColor,
      silent: silent,
      payload: shop.name,
    );
  }
}
