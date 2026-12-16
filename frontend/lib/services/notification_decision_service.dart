import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/notification_state_store.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

import '../utils/closest_shops.dart';
import 'location_service.dart';
import 'notification_service.dart';

class NotificationDecisionService {
  final GeofenceService _geofenceService;
  final NotificationService _notificationService;
  final LocationService _locationService;
  final ProductRepository _productRepository;
  final NotificationStateStore _stateStore;
  final DateTime Function() _clock;

  StreamSubscription? _geofenceSubscription;
  StreamSubscription? _shopsSubscription;
  Timer? _notificationDebouncetimer;
  final Set<String> _pendingNotificationGeofences = {};
  bool _checkNearbyShops = false;
  final duration = Duration(seconds: 5);

  static const Duration _alertPause = Duration(minutes: 20);
  final Map<String, DateTime> _lastAlertAt = {};
  Set<String> _announced = {};
  late final Future<Set<String>> _announcedBeforeRestart = _stateStore.load();

  NotificationDecisionService({
    required GeofenceService geofenceService,
    required NotificationService notificationService,
    required LocationService locationService,
    required ProductRepository productRepository,
    NotificationStateStore? stateStore,
    DateTime Function() clock = DateTime.now,
  }) : _geofenceService = geofenceService,
       _notificationService = notificationService,
       _locationService = locationService,
       _productRepository = productRepository,
       _stateStore = stateStore ?? NotificationStateStore(),
       _clock = clock;

  void initialize() {
    log(
      '[NotificationDecisionService] Initializing...',
      name: 'NotificationDecisionService',
    );
    _geofenceSubscription = _geofenceService.onGeofenceEvent.listen(
      _onGeofenceEvent,
    );
    _shopsSubscription = _geofenceService.onShopsUpdated.listen((_) {
      _checkNearbyShops = true;
      _startTimer();
    });
  }

  void dispose() {
    log(
      '[NotificationDecisionService] Disposing...',
      name: 'NotificationDecisionService',
    );
    _geofenceSubscription?.cancel();
    _shopsSubscription?.cancel();
    _notificationDebouncetimer?.cancel();
  }

  void _startTimer() {
    _notificationDebouncetimer?.cancel();
    _notificationDebouncetimer = Timer(duration, _processPendingNotifications);
  }

  void _onGeofenceEvent(AppGeofenceEvent event) {
    if (event.action == GeofenceAction.enter) {
      _pendingNotificationGeofences.add(event.identifier);
      _startTimer();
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
    if (_pendingNotificationGeofences.isEmpty && !_checkNearbyShops) return;

    final identifiers = _pendingNotificationGeofences.toSet();
    _pendingNotificationGeofences.clear();
    final checkNearbyShops = _checkNearbyShops;
    _checkNearbyShops = false;

    final currentLocation = await _locationService.getCurrentLocation();
    if (currentLocation == null) {
      log(
        '[NotificationDecisionService] Could not get current location. Aborting notification.',
        name: 'NotificationDecisionService',
      );
      return;
    }

    final userPosition = LatLng(currentLocation.latitude, currentLocation.longitude);
    final announcedBeforeRestart = await _announcedBeforeRestart;

    final enteredShops = identifiers
        .map((identifier) => _geofenceService.geofenceData[identifier])
        .whereType<ShopLocation>()
        .toList();
    final highlights = await _highlights(enteredShops, userPosition);

    log(
      '[NotificationDecisionService] Sending ${highlights.length} notifications.',
      name: 'NotificationDecisionService',
    );
    for (final highlight in highlights) {
      _notify(highlight, silent: _isPaused(highlight));
      _announced.addAll(_announcementsOf(highlight));
    }

    if (checkNearbyShops) {
      final nearby = await _highlights(_geofenceService.nearbyShops, userPosition);
      for (final highlight in nearby) {
        final missing = _announcementsOf(highlight).difference(_announced);
        if (missing.isEmpty) continue;
        _notify(highlight, silent: announcedBeforeRestart.containsAll(missing));
      }
      _announced = nearby.expand(_announcementsOf).toSet();
    }
    announcedBeforeRestart.removeAll(_announced);
    await _stateStore.save(_announced);
  }

  Future<List<ShopHighlight>> _highlights(
    List<ShopLocation> shops,
    LatLng userPosition,
  ) async {
    if (shops.isEmpty) return [];
    final productCategories = await _productRepository.resolveCategories(
      shops.expand((shop) => shop.products).toSet().toList(),
    );
    return closestShopHighlights(
      shops: shops,
      productCategories: productCategories,
      userPosition: userPosition,
    );
  }

  Set<String> _announcementsOf(ShopHighlight highlight) {
    final prefix = highlight.isTarget ? '${highlight.shopGroups.first}|' : '';
    return highlight.products.map((product) => '$prefix$product').toSet();
  }

  bool _isPaused(ShopHighlight highlight) {
    final now = _clock();
    return highlight.shopGroups.every((group) {
      final lastAlert = _lastAlertAt[group];
      return lastAlert != null && now.difference(lastAlert) < _alertPause;
    });
  }

  void _notify(ShopHighlight highlight, {required bool silent}) {
    if (!silent) {
      final now = _clock();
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
    if (highlight.isChain) return 'Ești lângă $shop, lanțul ales pentru: $products';
    return highlight.isTarget
        ? 'Ești lângă $shop, magazinul ales pentru: $products'
        : 'Ești lângă $shop. S-ar putea să găsești: $products';
  }

  static int notificationIdFor(String shopGroup) {
    return shopGroup.codeUnits.fold(7, (id, unit) => (id * 31 + unit) & 0x7fffffff);
  }
}
