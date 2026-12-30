import 'dart:async';
import 'dart:developer';
import 'dart:math' hide log;

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/location_unavailable_exception.dart';
import 'package:buy_beacon/utils/current_stock.dart';
import 'package:buy_beacon/utils/debug_file_logger.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/target_shops.dart';
import 'package:flutter/foundation.dart' show AsyncCallback, listEquals;
import 'package:google_maps_flutter/google_maps_flutter.dart';

typedef NearbyShop = ({ShopLocation shop, double distance});

class ShoppingOrchestrator {
  final ProductProvider _productProvider;
  final ProductRepository _productRepository;
  final GeofenceService _geofenceService;
  final LocationService _locationService;

  final _controller = StreamController<ShoppingState>.broadcast();

  Stream<ShoppingState> get onStateChanged => _controller.stream;

  ShoppingState _state = ShoppingState();

  ShoppingState get currentState => _state;

  bool _stopped = false;
  int _fetchNumber = 0;
  Future<void>? _geofenceUpdates;
  StockAnswer _chosenStock = const StockAnswer();
  bool _searchFailed = false;
  DateTime? _lastStockTime;
  static const Duration _recentStockAge = Duration(seconds: 30);
  final Duration editDelay;
  Timer? _editTimer;
  Timer? _retryTimer;
  int _retryAttempt = 0;
  static const Duration _initialRetryDelay = Duration(seconds: 30);
  static const Duration _maxRetryDelay = Duration(hours: 1);

  // Re-query the backend as the user roams, not just when the product list
  // changes -- otherwise shops that become newly relevant (or irrelevant)
  // while walking/driving are never discovered/dropped until the next edit.
  LatLng? _lastFetchLocation;
  DateTime? _lastFetchTime;
  static const double _refetchDistanceMeters = 300;
  static const Duration _minRefetchInterval = Duration(seconds: 30);

  // Tracelet throttles GPS polling (and eventually stops it) after ~180s
  // stationary (see the background-kill investigation), so
  // LocationService.userLocation can silently hold a fix from minutes ago --
  // e.g. from wherever the user was before walking somewhere new. A shop
  // search should reflect where the user actually is, so a cached fix older
  // than this is treated as stale and a fresh one is requested instead.
  static const Duration _maxCachedLocationAge = Duration(seconds: 60);

  ShoppingOrchestrator({
    this.editDelay = const Duration(milliseconds: 600),
    required ProductProvider productProvider,
    required ProductRepository productRepository,
    required GeofenceService geofenceService,
    required LocationService locationService,
  }) : _productProvider = productProvider,
       _productRepository = productRepository,
       _geofenceService = geofenceService,
       _locationService = locationService {
    _productProvider.onProductsChanged = _onProductsChanged;
    _locationService.addListener(_onLocationChanged);
  }

  void _onProductsChanged() {
    if (_stopped) return;
    _cancelRetryTimer();
    _editTimer?.cancel();
    if (_productProvider.products.isEmpty || editDelay == Duration.zero) {
      _fetchProductsAndShops();
      return;
    }
    // Invalidate in-flight results now, before the next search starts.
    _fetchNumber++;
    _editTimer = Timer(editDelay, _fetchProductsAndShops);
  }

  void _onLocationChanged() {
    if ((_editTimer?.isActive ?? false) || _state.isLoading || _searchedProducts().isEmpty) return;

    final currentLocation = _locationService.userLocation;
    if (currentLocation == null) return;
    final currentLatLng = LatLng(currentLocation.latitude, currentLocation.longitude);

    final now = DateTime.now();
    if (_lastFetchTime != null && now.difference(_lastFetchTime!) < _minRefetchInterval) {
      return;
    }

    final distanceMoved = _lastFetchLocation == null
        ? null
        : calculateDistance(_lastFetchLocation!, currentLatLng);
    final movedFar = distanceMoved == null || distanceMoved >= _refetchDistanceMeters;
    if (!movedFar) return;

    log(
      '[ShoppingOrchestrator] User moved >= ${_refetchDistanceMeters}m since last fetch. Refetching shops.',
      name: 'ShoppingOrchestrator',
    );
    DebugFileLogger().log(
      'ShoppingOrchestrator._onLocationChanged triggering refetch, '
      'distanceMoved=${distanceMoved?.toStringAsFixed(1)}m',
    );
    _cancelRetryTimer();
    _fetchProductsAndShops();
  }

  List<Product> _searchedProducts() {
    return _productProvider.products
        .where(
          (product) =>
              product.targetChain != null ||
              (product.targetShop == null && !_state.needsCategory(product.name)),
        )
        .toList();
  }

  Future<AppLocation?> _recentLocation() async {
    final cached = _locationService.userLocation;
    final timestamp = cached?.timestamp;
    final isFresh =
        timestamp != null && DateTime.now().difference(timestamp) < _maxCachedLocationAge;
    return isFresh ? cached : await _locationService.getCurrentLocation() ?? cached;
  }

  Future<List<NearbyShop>> findShopsFor(Product product) async {
    final location = await _recentLocation();
    if (location == null) throw const LocationUnavailableException();

    var shops = _state.shopLocations
        .where((shop) => shop.products.contains(product.name) && !shop.isChosenFor(product.name))
        .toList();
    if (shops.isEmpty) {
      shops = await _productRepository.findShopsForProducts(
        [Product(id: product.id, name: product.name)],
        latitude: location.latitude,
        longitude: location.longitude,
      );
    }
    return _closestFirst(shops, location);
  }

  Future<List<NearbyShop>> knownShops() async {
    if (_state.shopLocations.isEmpty) return [];
    final location = await _recentLocation();
    return location == null ? [] : _closestFirst(_state.shopLocations, location);
  }

  List<NearbyShop> _closestFirst(List<ShopLocation> shops, AppLocation location) {
    final position = LatLng(location.latitude, location.longitude);
    return shops
        .map(
          (shop) => (
            shop: shop,
            distance: calculateDistance(position, LatLng(shop.latitude, shop.longitude)),
          ),
        )
        .toList()
      ..sort((a, b) => a.distance.compareTo(b.distance));
  }

  Future<void> _followShops(List<ShopLocation> foundShops) {
    final products = _productProvider.products;
    return _follow(
      withChosenStock(withTargetShops(foundShops, products), products, _chosenStock),
    );
  }

  Future<void> _follow(List<ShopLocation> shops) async {
    final fetchNumber = _fetchNumber;
    // Tracelet applies a diff against mutable state. Finish one diff before
    // starting another and skip queued results superseded while waiting.
    final previous = _geofenceUpdates;
    final done = Completer<void>();
    _geofenceUpdates = done.future;
    try {
      if (previous != null) await previous;
      if (fetchNumber != _fetchNumber) return;
      await _geofenceService.addGeofences(shops);
      if (fetchNumber == _fetchNumber) _state = _state.copyWith(shopLocations: shops);
    } finally {
      done.complete();
    }
  }

  List<Product> _chosenProducts() {
    return _productProvider.products
        .where((product) => product.targetShop != null || product.targetChain != null)
        .toList();
  }

  Future<StockAnswer?> _readChosenStock(AppLocation? location) =>
      _readStock(_chosenProducts(), location);

  Future<StockAnswer?> _readStock(List<Product> products, AppLocation? location) async {
    try {
      return await _productRepository.findStock(
        products,
        latitude: location?.latitude,
        longitude: location?.longitude,
      );
    } catch (e, s) {
      log(
        'Could not read the stock.',
        name: 'ShoppingOrchestrator',
        error: e,
        stackTrace: s,
      );
      return null;
    }
  }

  Future<bool> _showChosenStock(int fetchNumber, Future<StockAnswer?> reading) async {
    final stock = await reading;
    if (fetchNumber != _fetchNumber) return false;
    if (!_searchFailed) {
      _state = _state.copyWith(
        hasConnectionError: stock == null && _searchedProducts().isEmpty,
      );
      stock == null ? _scheduleRetry(_refreshStock) : _cancelRetryTimer();
    }
    if (stock == null) return false;
    _chosenStock = stock;
    _updateShops(withChosenStock(_state.shopLocations, _productProvider.products, stock));
    return true;
  }

  void _updateShops(List<ShopLocation> shops) {
    _geofenceService.updateShops(shops);
    _state = _state.copyWith(shopLocations: shops);
  }

  Future<StockRefresh> refreshStock({bool onlyIfOld = false}) async {
    final lastStockTime = _lastStockTime;
    if (onlyIfOld &&
        !_searchFailed &&
        lastStockTime != null &&
        DateTime.now().difference(lastStockTime) < _recentStockAge) {
      return StockRefresh.skipped;
    }
    if (!_state.isLoading) _retryAttempt = 0;
    return _refreshStock();
  }

  Future<StockRefresh> _refreshStock() async {
    if (_stopped || _state.isLoading || (_editTimer?.isActive ?? false)) {
      return StockRefresh.skipped;
    }
    final searched = _searchedProducts();
    if (searched.isEmpty && _chosenProducts().isEmpty) return StockRefresh.skipped;
    if (_searchFailed || (searched.isNotEmpty && _lastFetchTime == null)) return _searchAgain();

    final fetchNumber = ++_fetchNumber;
    _retryTimer?.cancel();
    _state = _state.copyWith(hasConnectionError: false);
    _emitState(isLoading: true);
    final location = await _recentLocation();
    if (fetchNumber != _fetchNumber) return StockRefresh.skipped;
    if (searched.isNotEmpty && location != null && _isFarFromLastSearch(location)) {
      return _searchAgain();
    }
    final stock = await _readStock(
      location == null ? _chosenProducts() : {...searched, ..._chosenProducts()}.toList(),
      location,
    );
    if (fetchNumber != _fetchNumber) return StockRefresh.skipped;
    if (stock == null) {
      _scheduleRetry(_refreshStock);
    } else {
      _cancelRetryTimer();
      if (location != null || searched.isEmpty) _lastStockTime = DateTime.now();
      await _showCurrentStock(stock, location);
      if (fetchNumber != _fetchNumber) return StockRefresh.skipped;
    }
    _emitState(isLoading: false);
    if (stock == null) return StockRefresh.failed;
    return location == null && searched.isNotEmpty ? StockRefresh.noLocation : StockRefresh.done;
  }

  Future<StockRefresh> _searchAgain() async {
    _retryTimer?.cancel();
    final lastFetchTime = _lastFetchTime;
    final lastStockTime = _lastStockTime;
    await _fetchProductsAndShops();
    if (_state.isLoading) return StockRefresh.skipped;
    if (_searchFailed) return StockRefresh.failed;
    if (_searchedProducts().isNotEmpty && identical(_lastFetchTime, lastFetchTime)) {
      return StockRefresh.noLocation;
    }
    return identical(_lastStockTime, lastStockTime) ? StockRefresh.failed : StockRefresh.done;
  }

  bool _isFarFromLastSearch(AppLocation location) {
    final lastFetchLocation = _lastFetchLocation;
    return lastFetchLocation == null ||
        calculateDistance(lastFetchLocation, LatLng(location.latitude, location.longitude)) >=
            _refetchDistanceMeters;
  }

  Future<void> _showCurrentStock(StockAnswer stock, AppLocation? location) async {
    _chosenStock = stock;
    final shops = withCurrentStock(
      _state.shopLocations,
      _productProvider.products,
      stock,
      location == null ? null : LatLng(location.latitude, location.longitude),
    );
    final before = _state.shopLocations;
    final isOnlyStockChanged =
        shops.length == before.length &&
        shops.indexed.every((entry) => _hasSameProducts(entry.$2, before[entry.$1]));
    _updateShops(shops);
    if (isOnlyStockChanged) return;
    _emitState();
    try {
      await _follow(shops);
    } catch (e, s) {
      log('Could not follow the shops.', name: 'ShoppingOrchestrator', error: e, stackTrace: s);
    }
  }

  bool _hasSameProducts(ShopLocation shop, ShopLocation before) =>
      shop.shopId == before.shopId &&
      shop.latitude == before.latitude &&
      shop.longitude == before.longitude &&
      listEquals(shop.products, before.products);

  Future<void> _refreshCachedShops() async {
    final products = _productProvider.products;
    if (_state.shopLocations.isEmpty &&
        _chosenProducts().isEmpty &&
        _geofenceUpdates == null) {
      return;
    }
    final active = _searchedProducts().map((product) => product.name).toSet();
    final cached = <ShopLocation>[];
    for (final shop in _state.shopLocations) {
      // Rebuild explicit choices from the current list, never from a previous assignment.
      final remaining = shop.products
          .where((name) => active.contains(name) && !shop.isChosenFor(name))
          .toList();
      if (remaining.isNotEmpty ||
          (shop.chainId != null && products.any((p) => p.targetChain?.id == shop.chainId))) {
        cached.add(shop.copyWith(products: remaining, targetProducts: [], chainProducts: []));
      }
    }
    try {
      await _followShops(cached);
    } catch (e, s) {
      log(
        'Could not follow the chosen shops.',
        name: 'ShoppingOrchestrator',
        error: e,
        stackTrace: s,
      );
    }
  }

  Future<void> _fetchProductsAndShops() async {
    if (_stopped) return;
    final fetchNumber = ++_fetchNumber;
    log('[ShoppingOrchestrator] _fetchProductsAndShops called.', name: 'ShoppingOrchestrator');
    // _emitState(isLoading: true);
    _state = _state.copyWith(isLoading: true, hasConnectionError: false);
    _controller.add(_state);
    _searchFailed = false;
    Future<StockAnswer?>? chosenStock;
    var isSearched = false;
    try {
      final productCategories = await _productRepository.resolveCategories(
        _productProvider.products.map((product) => product.name).toList(),
      );
      if (fetchNumber != _fetchNumber) return;
      _state = _state.copyWith(
        productCategories: {..._state.productCategories, ...productCategories},
      );
      final products = _searchedProducts();

      if (products.isEmpty) {
        log('[ShoppingOrchestrator] No products to search for.', name: 'ShoppingOrchestrator');
        chosenStock = _readChosenStock(_locationService.userLocation);
        isSearched = true;
        await _followShops([]);
        return;
      }
      log(
        '[ShoppingOrchestrator] Fetching shops for ${products.length} products.',
        name: 'ShoppingOrchestrator',
      );

      final currentLocation = await _recentLocation();
      if (fetchNumber != _fetchNumber) return;
      chosenStock = _readChosenStock(currentLocation);

      if (currentLocation == null) {
        DebugFileLogger().log(
          'ShoppingOrchestrator._fetchProductsAndShops is waiting for a location',
        );
        await _refreshCachedShops();
        return;
      }
      _lastFetchLocation = LatLng(currentLocation.latitude, currentLocation.longitude);
      _lastFetchTime = DateTime.now();

      final shopLocations = await _productRepository.findShopsForProducts(
        products,
        latitude: currentLocation.latitude,
        longitude: currentLocation.longitude,
      );
      if (fetchNumber != _fetchNumber) return;
      log(
        '[ShoppingOrchestrator] Fetched ${shopLocations.length} shop locations. Now adding geofences.',
        name: 'ShoppingOrchestrator',
      );
      DebugFileLogger().log(
        'ShoppingOrchestrator._fetchProductsAndShops fetched ${shopLocations.length} shops '
        'at lat=${currentLocation.latitude} lng=${currentLocation.longitude}: '
        '${shopLocations.map((s) => s.name).join(', ')}',
      );
      await _followShops(shopLocations);

      log('[ShoppingOrchestrator] Finished calling addGeofences.', name: 'ShoppingOrchestrator');

      if (fetchNumber != _fetchNumber) return;
      _state = _state.copyWith(hasConnectionError: false);
      _retryAttempt = 0;
      isSearched = true;
    } catch (e, s) {
      if (fetchNumber != _fetchNumber) return;
      log('[ShoppingOrchestrator] EXECUTION: Entered CATCH block in _fetchProductsAndShops!');
      log(
        'Failed to update shops or geofences',
        name: 'ShoppingOrchestrator',
        error: e,
        stackTrace: s,
      );
      _searchFailed = true;
      _state = _state.copyWith(hasConnectionError: true);
      log(
        '[ShoppingOrchestrator] State updated in CATCH block: hasConnectionError = ${_state.hasConnectionError}, isLoading = ${_state.isLoading}',
      );
      _scheduleRetry(_fetchProductsAndShops);
      await _refreshCachedShops();
    } finally {
      if (chosenStock != null && fetchNumber == _fetchNumber) {
        if (_chosenProducts().isNotEmpty) {
          _controller.add(_state.copyWith(hasConnectionError: false));
        }
        final isStockRead = await _showChosenStock(fetchNumber, chosenStock);
        if (isSearched && isStockRead) _lastStockTime = DateTime.now();
      }
      log(
        '[ShoppingOrchestrator] State BEFORE emit in FINALLY: hasConnectionError = ${_state.hasConnectionError}',
      );
      if (fetchNumber == _fetchNumber) _emitState(isLoading: false);
    }
  }

  void _scheduleRetry(AsyncCallback retry) {
    _retryTimer?.cancel();
    _retryAttempt++;

    final delayInSeconds = _initialRetryDelay.inSeconds * pow(2, min(_retryAttempt, 7)).toInt();
    final cappedDelay = Duration(seconds: min(delayInSeconds, _maxRetryDelay.inSeconds));

    log(
      'Scheduling retry attempt #$_retryAttempt in ${cappedDelay.inMinutes} minutes.',
      name: 'ShoppingOrchestrator',
    );

    _retryTimer = Timer(cappedDelay, () {
      log('Executing retry attempt #$_retryAttempt.', name: 'ShoppingOrchestrator');
      retry();
    });
  }

  void _cancelRetryTimer() {
    if (_retryTimer?.isActive ?? false) {
      _retryTimer!.cancel();
      log('Retry timer cancelled.', name: 'ShoppingOrchestrator');
    }
    _retryAttempt = 0;
  }

  void _emitState({bool? isLoading}) {
    if (isLoading != null) {
      _state = _state.copyWith(isLoading: isLoading);
    }
    log(
      '[ShoppingOrchestrator] Emitting state in _emitState: hasConnectionError = ${_state.hasConnectionError}, isLoading = ${_state.isLoading}',
    );
    _controller.add(_state);
  }

  void _stopUpdates() {
    if (_stopped) return;
    _stopped = true;
    _editTimer?.cancel();
    _fetchNumber++;
    _cancelRetryTimer();
    _productProvider.onProductsChanged = null;
    _locationService.removeListener(_onLocationChanged);
  }

  Future<void> shutdown() async {
    log('[ShoppingOrchestrator] Shutting down.', name: 'ShoppingOrchestrator');
    DebugFileLogger().log('ShoppingOrchestrator.shutdown requested by the user');
    _stopUpdates();
    await _geofenceUpdates;
    await _geofenceService.stopMonitoring();
    await _locationService.stopTracking();
  }

  void dispose() {
    _controller.close();
    _stopUpdates();
  }
}
