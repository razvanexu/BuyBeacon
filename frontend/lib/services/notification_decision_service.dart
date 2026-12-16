import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/app_geofence_event.dart';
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
    final highlights = closestShopHighlights(
      shops: shops,
      productCategories: productCategories,
      userPosition: LatLng(currentLocation.latitude, currentLocation.longitude),
    );

    log(
      '[NotificationDecisionService] Sending ${highlights.length} notifications.',
      name: 'NotificationDecisionService',
    );
    highlights.forEach(_notify);
  }

  void _notify(ShopHighlight highlight) {
    final now = _clock();
    final silent = highlight.shopGroups.every((group) {
      final lastAlert = _lastAlertAt[group];
      return lastAlert != null && now.difference(lastAlert) < _alertPause;
    });
    if (!silent) {
      for (final group in highlight.shopGroups) {
        _lastAlertAt[group] = now;
      }
    }

    for (final group in highlight.shopGroups.skip(1)) {
      _notificationService.cancelNotification(notificationIdFor(group));
    }
    _notificationService.showNotification(
      id: notificationIdFor(highlight.shopGroups.first),
      title: 'BuyBeacon',
      body: _body(highlight),
      color: highlight.style.notificationColor,
      icon: highlight.style.notificationIcon,
      silent: silent,
      payload: highlight.shop.name,
    );
  }

  String _body(ShopHighlight highlight) {
    final shop = highlight.shop.name;
    final products = highlight.products.join(', ');
    return highlight.isTarget
        ? 'Ești lângă $shop, magazinul ales pentru: $products'
        : 'Ești lângă $shop. S-ar putea să găsești: $products';
  }

  static int notificationIdFor(String shopGroup) {
    return shopGroup.codeUnits.fold(7, (id, unit) => (id * 31 + unit) & 0x7fffffff);
  }
}
