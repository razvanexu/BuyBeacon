import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/app_geofence_event.dart';
import 'package:buy_beacon/models/notification_state.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/reminder.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/notification_state_store.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

import '../utils/closest_shops.dart';
import '../utils/stock_texts.dart';
import 'location_service.dart';
import 'notification_service.dart';

class NotificationDecisionService {
  final GeofenceService _geofenceService;
  final NotificationService _notificationService;
  final LocationService _locationService;
  final ProductRepository _productRepository;
  final ProductProvider _productProvider;
  final SettingsService _settingsService;
  final NotificationStateStore _stateStore;
  final DateTime Function() _clock;

  StreamSubscription? _geofenceSubscription;
  StreamSubscription? _shopsSubscription;
  Timer? _notificationDebouncetimer;
  Future<void>? _running;
  final Set<String> _pendingNotificationGeofences = {};
  final duration = Duration(seconds: 5);

  static const Duration _alertPause = Duration(minutes: 20);
  final Map<String, DateTime> _lastAlertAt = {};
  final Map<String, ShopLocation> _announcedAt = {};
  final Map<String, String> _reminderKeys = {};
  final Map<String, Reminder> _reminders = {};
  Set<String> _knownAnnouncements = {};
  late final Future<void> _restored = _restore();

  NotificationDecisionService({
    required GeofenceService geofenceService,
    required NotificationService notificationService,
    required LocationService locationService,
    required ProductRepository productRepository,
    required ProductProvider productProvider,
    required SettingsService settingsService,
    NotificationStateStore? stateStore,
    DateTime Function() clock = DateTime.now,
  }) : _geofenceService = geofenceService,
       _notificationService = notificationService,
       _locationService = locationService,
       _productRepository = productRepository,
       _productProvider = productProvider,
       _settingsService = settingsService,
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
    _shopsSubscription = _geofenceService.onShopsUpdated.listen((_) => _startTimer());
    _productProvider.addListener(_startTimer);
    _settingsService.addListener(_startTimer);
  }

  void dispose() {
    log(
      '[NotificationDecisionService] Disposing...',
      name: 'NotificationDecisionService',
    );
    _geofenceSubscription?.cancel();
    _shopsSubscription?.cancel();
    _productProvider.removeListener(_startTimer);
    _settingsService.removeListener(_startTimer);
    _notificationDebouncetimer?.cancel();
  }

  void _startTimer() {
    if (_notificationDebouncetimer?.isActive ?? false) return;
    _notificationDebouncetimer = Timer(duration, _processPendingNotifications);
  }

  void _onGeofenceEvent(AppGeofenceEvent event) {
    if (event.action == GeofenceAction.enter) {
      _pendingNotificationGeofences.add(event.identifier);
      _startTimer();
    } else if (event.action == GeofenceAction.exit) {
      _pendingNotificationGeofences.remove(event.identifier);
      _startTimer();
    }
  }

  Future<void> _processPendingNotifications() async {
    final previous = _running;
    final done = Completer<void>();
    _running = done.future;
    try {
      if (previous != null) await previous;
      await _updateReminders();
    } finally {
      done.complete();
    }
  }

  Future<void> _restore() async {
    final state = await _stateStore.load();
    _knownAnnouncements = {...state.knownAnnouncements};
    _lastAlertAt.addAll(state.lastAlerts);
    for (final reminder in state.reminders) {
      _reminders[reminder.key] = reminder;
    }
  }

  Future<void> _updateReminders() async {
    final location =
        await _locationService.getCurrentLocation() ?? _locationService.userLocation;
    await _restored;
    if (!_productProvider.isInitialized || _geofenceService.isUpdating) return;

    final products = _productProvider.products.toList();
    final followed = _geofenceService.geofenceData;
    final leftShops = _announcedAt.values.toSet()..removeWhere(_geofenceService.isInside);
    var entered = <ShopLocation>{};
    var highlights = <ShopHighlight>[];
    if (location != null) {
      entered = {
        for (final identifier in _pendingNotificationGeofences)
          if (_geofenceService.activeGeofenceIdentifiers.contains(identifier))
            ?followed[identifier],
      };
      _pendingNotificationGeofences.clear();
      highlights = await _highlights(
        {...entered, ..._geofenceService.nearbyShops},
        LatLng(location.latitude, location.longitude),
      );
    }
    final onScreen =
        await _notificationService.activeReminderIds() ??
        _reminders.keys.map(notificationIdFor).toSet();
    bool isOpen(String key) => onScreen.contains(notificationIdFor(key));
    final open = {
      for (final MapEntry(:key, value: reminder) in _reminders.entries)
        if (isOpen(key)) ...reminder.announcements,
    };

    final updates = <String, Reminder>{};
    final alertedGroups = <String>{};
    final alertingKeys = <String>{};
    for (final highlight in highlights) {
      final isEntered = entered.contains(highlight.shop);
      final offer = _reminderFor(highlight, products);
      final news = offer.products
          .where((product) => isEntered || _isNews(product.announcement, leftShops))
          .toList();
      final reminder = offer.withProducts([
        for (final product in offer.products)
          if (news.contains(product) || open.contains(product.announcement)) product,
      ]);
      if (reminder.products.isEmpty) continue;
      final shown = isOpen(reminder.key) ? _reminders[reminder.key] : null;
      if (news.isEmpty && (shown?.isSameAs(reminder) ?? false)) continue;
      updates[highlight.key] = reminder;
      final groupsToAlert = {
        for (final product in news)
          if (_deservesSound(
            product.announcement,
            group: highlight.groupByProduct[product.name]!,
            isEntered: isEntered,
          ))
            highlight.groupByProduct[product.name]!,
      };
      for (final announcement in reminder.announcements) {
        _announcedAt[announcement] = highlight.shop;
        _reminderKeys[announcement] = reminder.key;
      }
      if (alertedGroups.containsAll(groupsToAlert)) continue;
      alertedGroups.addAll(
        reminder.products.map((product) => highlight.groupByProduct[product.name]!),
      );
      alertingKeys.add(highlight.key);
    }
    final wanted = products.map(_announcementOf).toSet();
    for (final reminder in _reminders.values.toList()) {
      if (updates.containsKey(reminder.key)) continue;
      final current = _currentReminder(reminder, wanted, followed.values);
      if (current.products.isEmpty) {
        _reminders.remove(reminder.key);
      } else if (isOpen(reminder.key) && !current.isSameAs(reminder)) {
        updates[reminder.key] = current;
      }
    }

    _reminders.addAll(updates);
    for (final group in alertedGroups) {
      _lastAlertAt[group] = _clock();
    }
    _announcedAt.removeWhere((announcement, _) => !wanted.contains(announcement));
    _reminderKeys.removeWhere((announcement, _) => !wanted.contains(announcement));
    _knownAnnouncements = {
      ..._knownAnnouncements.where(wanted.contains),
      for (final product in products)
        if (followed.values.any((shop) => _isOffered(product, shop))) _announcementOf(product),
    };

    for (final id in onScreen.difference(_reminders.keys.map(notificationIdFor).toSet())) {
      await _notificationService.cancelNotification(id);
    }
    for (final MapEntry(:key, value: reminder) in updates.entries) {
      await _show(reminder, silent: !alertingKeys.contains(key));
    }
    await _stateStore.save(
      NotificationState(
        knownAnnouncements: _knownAnnouncements,
        lastAlerts: {
          for (final MapEntry(key: group, value: time) in _lastAlertAt.entries)
            if (_isRecent(time)) group: time,
        },
        reminders: _reminders.values.toList(),
      ),
    );
  }

  Reminder _currentReminder(
    Reminder reminder,
    Set<String> wanted,
    Iterable<ShopLocation> followed,
  ) {
    final shop = followed.where((shop) => shop.key == reminder.shopKey).firstOrNull;
    return reminder.withProducts([
      for (final product in reminder.products)
        if (wanted.contains(product.announcement) &&
            (_reminderKeys[product.announcement] ?? reminder.key) == reminder.key &&
            (shop == null || shop.products.contains(product.name)))
          (
            announcement: product.announcement,
            name: product.name,
            stock: shop == null ? product.stock : shop.availability[product.name],
          ),
    ]);
  }

  Future<List<ShopHighlight>> _highlights(
    Set<ShopLocation> shops,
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
      preferStockWithin: _settingsService.shopPreference == ShopPreference.inStock
          ? double.infinity
          : 0,
    );
  }

  Reminder _reminderFor(ShopHighlight highlight, List<Product> products) {
    final shop = highlight.shop;
    return Reminder(
      key: highlight.key,
      shopKey: shop.key,
      shopName: shop.name,
      isChosen: highlight.isTarget,
      style: highlight.style,
      products: [
        for (final name in highlight.products)
          for (final product in products)
            if (product.name == name && _isOffered(product, shop))
              (
                announcement: _announcementOf(product),
                name: name,
                stock: shop.availability[name],
              ),
      ],
    );
  }

  String _announcementOf(Product product) {
    final targetShop = product.targetShop;
    final targetChain = product.targetChain;
    if (targetShop != null) return 'target:${targetShop.shopId}|${product.name}';
    if (targetChain != null) return 'chain:${targetChain.id}|${product.name}';
    return product.name;
  }

  bool _isOffered(Product product, ShopLocation shop) {
    final targetShop = product.targetShop;
    final targetChain = product.targetChain;
    if (targetShop != null) {
      return shop.targetProducts.contains(product.name) && shop.hasId(targetShop.shopId);
    }
    if (targetChain != null) {
      return shop.chainProducts.contains(product.name) && shop.chainId == targetChain.id;
    }
    return shop.products.contains(product.name) && !shop.isChosenFor(product.name);
  }

  bool _isNews(String announcement, Set<ShopLocation> leftShops) {
    final announcedAt = _announcedAt[announcement];
    return announcedAt == null || leftShops.contains(announcedAt);
  }

  bool _deservesSound(String announcement, {required String group, required bool isEntered}) {
    if (!_knownAnnouncements.contains(announcement)) return true;
    if (!isEntered && !_announcedAt.containsKey(announcement)) return false;
    final lastAlert = _lastAlertAt[group];
    return lastAlert == null || !_isRecent(lastAlert);
  }

  bool _isRecent(DateTime alert) => _clock().difference(alert) < _alertPause;

  Future<void> _show(Reminder reminder, {required bool silent}) {
    return _notificationService.showNotification(
      id: notificationIdFor(reminder.key),
      title: reminder.isChosen ? chosenShopTitle(reminder.shopName) : reminder.shopName,
      body: stockText({for (final product in reminder.products) product.name: product.stock}),
      color: reminder.style.notificationColor,
      icon: reminder.style.notificationIcon,
      silent: silent,
      payload: reminder.shopName,
    );
  }

  static int notificationIdFor(String key) {
    return key.codeUnits.fold(7, (id, unit) => (id * 31 + unit) & 0x7fffffff);
  }
}
