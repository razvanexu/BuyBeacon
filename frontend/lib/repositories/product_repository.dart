import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/services/account_list_api_service.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:buy_beacon/services/session_service.dart';

class ProductRepository {
  final DatabaseService _databaseService;
  final ApiService _apiService;
  final AccountListApiService _accountListApiService;
  final SessionService? _sessionService;
  final Map<String, String> _categoryCache = {};
  Future<void> _lastAccountOperation = Future.value();

  static const Duration _categoryLookupTimeout = Duration(seconds: 5);

  ProductRepository({
    DatabaseService? databaseService,
    ApiService? apiService,
    AccountListApiService? accountListApiService,
    SessionService? sessionService,
  }) : _databaseService = databaseService ?? DatabaseService(),
      _apiService = apiService ?? ApiService(),
      _accountListApiService = accountListApiService ?? AccountListApiService(),
      _sessionService = sessionService;

  Future<List<Product>> getAllProducts() {
    final owner = _sessionService?.listOwner;
    return owner == null
        ? _databaseService.getProducts()
        : _databaseService.getAccountProducts(owner);
  }

  Future<void> addProduct(Product product) async {
    if (_sessionService?.listOwner == null) {
      await _databaseService.addProduct(product);
      return;
    }
    await _withAccount((token, owner) async {
      try {
        final added = await _accountListApiService.addProduct(token, product.name);
        if (_isOwner(owner)) await _databaseService.addAccountProduct(owner, added);
      } on ApiException catch (e) {
        if (e.code == ApiException.productAlreadyInList) await _download(token, owner);
        rethrow;
      }
    });
  }

  Future<void> deleteProduct(int id) async {
    if (_sessionService?.listOwner == null) {
      await _databaseService.deleteProduct(id);
      return;
    }
    await _withAccount((token, owner) async {
      try {
        await _accountListApiService.deleteProduct(token, id);
      } on ApiException catch (e) {
        if (e.code != ApiException.productNotFound) rethrow;
      }
      await _databaseService.deleteAccountProduct(id);
    });
  }

  Future<List<Product>> getGuestProducts() => _databaseService.getProducts();

  Future<List<ApiException>> moveGuestListToAccount() async {
    final refusals = <ApiException>[];
    await _withAccount((token, owner) async {
      for (final product in await _databaseService.getProducts()) {
        if (!_isOwner(owner)) return;
        try {
          await _accountListApiService.addProduct(token, product.name);
        } on ApiException catch (e) {
          final status = e.statusCode ?? 500;
          if (status == 401 || status == 429 || status >= 500) rethrow;
          if (e.code != ApiException.productAlreadyInList) {
            refusals.add(e);
            continue;
          }
        }
        await _databaseService.deleteProduct(product.id!);
      }
    });
    return refusals;
  }

  Future<void> refreshAccountList() => _withAccount(_download);

  Future<void> clearAccountList() => _databaseService.clearAccountProducts();

  Future<void> _download(String token, String owner) async {
    final products = await _accountListApiService.getProducts(token);
    if (_isOwner(owner)) await _databaseService.replaceAccountProducts(owner, products);
  }

  bool _isOwner(String owner) => _sessionService?.listOwner == owner;

  Future<void> _withAccount(Future<void> Function(String token, String owner) action) {
    final owner = _sessionService?.listOwner;
    final operation = _lastAccountOperation.then((_) async {
      final token = _sessionService?.token;
      if (token == null || owner == null || !_isOwner(owner)) {
        throw ApiException('Not logged in', statusCode: 401, code: ApiException.loginRequired);
      }
      try {
        await action(token, owner);
      } on ApiException catch (e) {
        if (e.statusCode == 401) await _sessionService?.expire(token);
        rethrow;
      }
    });
    _lastAccountOperation = operation.catchError((_) {});
    return operation;
  }

  Future<List<ShopLocation>> findShopsForProducts(
    List<Product> products, {
    double? latitude,
    double? longitude,
  }) async {
    if (products.isEmpty) return [];

    final token = _sessionService?.token;
    try {
      return await _apiService.findShops(
        products,
        latitude: latitude,
        longitude: longitude,
        token: token,
      );
    } on ApiException catch (e) {
      if (token == null || e.statusCode != 401) rethrow;
      await _sessionService?.expire(token);
      return _apiService.findShops(products, latitude: latitude, longitude: longitude);
    }
  }

  Future<String?> getProductCategory(String product) {
    return _apiService.getProductCategory(product);
  }

  Future<Map<String, String>> resolveCategories(Iterable<String> products) async {
    final names = products.toSet().toList();
    final categories = await Future.wait(names.map(_resolveCategory));
    return Map.fromIterables(names, categories);
  }

  Future<String> _resolveCategory(String product) async {
    final key = _categoryKey(product);
    final cached = _categoryCache[key];
    if (cached != null) return cached;

    try {
      final category = await _apiService
          .getProductCategory(product)
          .timeout(_categoryLookupTimeout);
      if (category != null) {
        _categoryCache[key] = category;
        return category;
      }
    } catch (e, s) {
      log(
        'Category lookup failed for "$product".',
        name: 'ProductRepository',
        error: e,
        stackTrace: s,
      );
    }
    return CategoryStyle.store.code;
  }

  Future<void> saveProductCategory(String product, String category) async {
    await _apiService.saveProductCategory(product, category);
    _categoryCache.remove(_categoryKey(product));
  }

  String _categoryKey(String product) => Product.normalizeName(product).toLowerCase();

  Future<List<CategoryOption>> getCategoryOptions() {
    return _apiService.getCategoryOptions();
  }
}
