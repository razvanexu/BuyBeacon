import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/services/account_list_api_service.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';

typedef _SearchRequest<T> =
    Future<T> Function(List<Product> products, {String? token, String? guestId});

class ProductRepository {
  final DatabaseService _databaseService;
  final ApiService _apiService;
  final AccountListApiService _accountListApiService;
  final SessionService? _sessionService;
  final GuestService? _guestService;
  final DateTime Function() _clock;
  final Map<String, (ProductCategory, DateTime)> _categoryCache = {};
  String? _categoryCacheToken;
  int _categoryCacheVersion = 0;
  List<StoreChain> _chains = [];
  Future<void> _lastAccountOperation = Future.value();

  static const Duration _categoryLookupTimeout = Duration(seconds: 5);
  static const Duration _categoryCacheLifetime = Duration(minutes: 5);

  ProductRepository({
    DatabaseService? databaseService,
    ApiService? apiService,
    AccountListApiService? accountListApiService,
    SessionService? sessionService,
    GuestService? guestService,
    DateTime Function() clock = DateTime.now,
  }) : _databaseService = databaseService ?? DatabaseService(),
      _apiService = apiService ?? ApiService(),
      _accountListApiService = accountListApiService ?? AccountListApiService(),
      _sessionService = sessionService,
      _guestService = guestService,
      _clock = clock;

  Future<List<Product>> getAllProducts() {
    final owner = _sessionService?.listOwner;
    return owner == null
        ? _databaseService.getProducts()
        : _databaseService.getAccountProducts(owner);
  }

  Future<void> addProduct(
    Product product, {
    StoreChoice store = const StoreChoice.anywhere(),
  }) async {
    if (_sessionService?.listOwner == null) {
      final products = await _databaseService.getProducts();
      final name = Product.nameKey(product.name);
      if (products.any((saved) => Product.nameKey(saved.name) == name)) {
        throw ApiException('Duplicate product', code: ApiException.productAlreadyInList);
      }
      await _requireGuestSpace();
      await _databaseService.addProduct(product);
      return;
    }
    var isAdded = false;
    try {
      await _withAccount((token, owner) async {
        final Product added;
        try {
          added = await _accountListApiService.addProduct(token, product.name);
        } on ApiException catch (e) {
          if (e.code == ApiException.productAlreadyInList) await _download(token, owner);
          rethrow;
        }
        isAdded = true;
        if (_isOwner(owner)) await _databaseService.addAccountProduct(owner, added);
        if (!store.isAnywhere) await _setStore(token, owner, added, store);
      });
    } catch (e) {
      if (isAdded) throw ProductAddedWithoutStoreException(e);
      rethrow;
    }
  }

  Future<void> restoreProduct(Product product) async {
    if (_sessionService?.listOwner == null) {
      await _databaseService.addProduct(product);
    } else {
      await addProduct(product, store: StoreChoice.of(product));
    }
  }

  Future<void> checkGuestLimit() async {
    if (_sessionService?.listOwner != null) return;
    await _guestService?.refreshLimit();
    await _requireGuestSpace();
  }

  Future<void> _requireGuestSpace() async {
    final guest = _guestService;
    if (guest == null) return;
    final products = await _databaseService.getProducts();
    if (products.length >= guest.maxProducts) throw GuestLimitException(guest.maxProducts);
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

  Future<void> moveProducts(List<Product> products, StoreChoice store) async {
    var moved = 0;
    ApiException? missing;
    for (final product in products) {
      try {
        await _withAccount((token, owner) => _setStore(token, owner, product, store));
        moved++;
      } catch (e) {
        if (e is ApiException && e.code == ApiException.productNotFound) {
          missing = e;
          continue;
        }
        if (moved == 0) rethrow;
        throw ProductsPartlyMovedException(moved, products.length, e);
      }
    }
    if (moved == 0 && missing != null) throw missing;
  }

  Future<List<StoreChain>> getChains() async {
    if (_chains.isEmpty) {
      await _withAccount((token, _) async {
        _chains = await _accountListApiService.getChains(token);
      });
    }
    return _chains;
  }

  Future<void> _setStore(String token, String owner, Product product, StoreChoice store) async {
    final id = product.id!;
    final usesChain = store.isChain || (store.isAnywhere && product.targetChain != null);
    try {
      final updated = usesChain
          ? await _accountListApiService.setTargetChain(token, id, store.chainId)
          : await _accountListApiService.setTargetShop(token, id, store.shopId);
      if (_isOwner(owner)) await _databaseService.addAccountProduct(owner, updated);
    } on ApiException catch (e) {
      if (e.code == ApiException.productNotFound) await _download(token, owner);
      rethrow;
    }
  }

  Future<List<Product>> getGuestProducts() => _databaseService.getProducts();

  Future<List<ApiException>> moveGuestListToAccount() async {
    final refusals = <ApiException>[];
    await _withAccount((token, owner) async {
      final guestProducts = await _databaseService.getProducts();
      if (guestProducts.isEmpty) return;
      final accountNames = {
        for (final product in await _accountListApiService.getProducts(token))
          Product.nameKey(product.name): product.name,
      };
      for (final product in guestProducts) {
        if (!_isOwner(owner)) return;
        final key = Product.nameKey(product.name);
        final name = accountNames[key] ?? product.name;
        try {
          await _accountListApiService.addProduct(token, name);
        } on ApiException catch (e) {
          final status = e.statusCode ?? 500;
          if (status == 401 || status == 429 || status >= 500) rethrow;
          if (e.code != ApiException.productAlreadyInList) {
            refusals.add(e);
            continue;
          }
        }
        accountNames[key] = name;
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
  }) {
    return _search(
      products,
      nothing: const [],
      request: (searched, {token, guestId}) => _apiService.findShops(
        searched,
        latitude: latitude,
        longitude: longitude,
        token: token,
        guestId: guestId,
      ),
    );
  }

  Future<StockAnswer> findStock(
    List<Product> products, {
    double? latitude,
    double? longitude,
  }) {
    return _search(
      products,
      nothing: const StockAnswer(),
      request: (searched, {token, guestId}) => _apiService.findStock(
        searched,
        latitude: latitude,
        longitude: longitude,
        token: token,
        guestId: guestId,
      ),
    );
  }

  Future<T> _search<T>(
    List<Product> products, {
    required T nothing,
    required _SearchRequest<T> request,
  }) async {
    if (products.isEmpty) return nothing;

    final token = _sessionService?.token;
    if (token == null) return _searchAsGuest(products, nothing: nothing, request: request);
    try {
      return await request(products, token: token);
    } on ApiException catch (e) {
      if (e.statusCode != 401) rethrow;
      await _sessionService?.expire(token);
      return _searchAsGuest(products, nothing: nothing, request: request);
    }
  }

  Future<T> _searchAsGuest<T>(
    List<Product> allProducts, {
    required T nothing,
    required _SearchRequest<T> request,
  }) async {
    final products = allProducts.where((product) => product.targetChain == null).toList();
    if (products.isEmpty) return nothing;
    final guest = _guestService;
    final guestId = await guest?.id;
    Future<T> search() {
      return request(
        guest == null ? products : products.take(guest.maxProducts).toList(),
        guestId: guestId,
      );
    }

    if (guest == null) return search();
    if (products.length > guest.maxProducts) await guest.refreshLimit();
    final usedLimit = guest.maxProducts;
    try {
      return await search();
    } on ApiException catch (e) {
      if (e.code != ApiException.productLimitExceeded) rethrow;
      await guest.refreshLimit();
      if (guest.maxProducts >= usedLimit) rethrow;
      return search();
    }
  }

  Future<ProductCategory> getProductCategory(String product) {
    final token = _sessionService?.token;
    return token == null
        ? _apiService.getProductCategory(product)
        : _apiService.getProductCategory(product, token: token);
  }

  Future<Map<String, ProductCategory>> resolveCategories(Iterable<String> products) async {
    final names = products.toSet().toList();
    final categories = await Future.wait(names.map(_resolveCategory));
    return {
      for (final (index, name) in names.indexed) name: ?categories[index],
    };
  }

  Future<ProductCategory?> _resolveCategory(String product) async {
    final token = _sessionService?.token;
    if (_categoryCacheToken != token) {
      _categoryCacheToken = token;
      _categoryCache.clear();
      _categoryCacheVersion++;
    }
    final version = _categoryCacheVersion;
    final key = Product.nameKey(product);
    final cached = _categoryCache[key];
    if (cached != null && _clock().difference(cached.$2) < _categoryCacheLifetime) {
      return cached.$1;
    }

    try {
      final category = await getProductCategory(product).timeout(_categoryLookupTimeout);
      if (token != _sessionService?.token || version != _categoryCacheVersion) return null;
      if (category.isChosen) _categoryCache[key] = (category, _clock());
      return category;
    } catch (e, s) {
      log(
        'Category lookup failed for "$product".',
        name: 'ProductRepository',
        error: e,
        stackTrace: s,
      );
      final isSameAccount = token == _sessionService?.token && version == _categoryCacheVersion;
      return isSameAccount ? cached?.$1 : null;
    }
  }

  Future<void> saveProductCategory(String product, String categoryId) async {
    final token = _sessionService?.token;
    try {
      if (token == null) {
        await _apiService.saveProductCategory(product, categoryId);
      } else {
        await _apiService.saveProductCategory(product, categoryId, token: token);
      }
    } on ApiException catch (e) {
      if (token != null && e.statusCode == 401) await _sessionService?.expire(token);
      rethrow;
    }
    _categoryCacheVersion++;
    _categoryCache.remove(Product.nameKey(product));
  }

  Future<List<CategoryOption>> searchCategories(String query) {
    return _apiService.searchCategories(query);
  }

  Future<List<CategoryOption>> getMainCategories() {
    return _apiService.getMainCategories();
  }
}
