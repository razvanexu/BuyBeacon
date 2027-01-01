import 'dart:collection';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:flutter/foundation.dart';

/// Manages the application state for the product list.
///
/// This provider is responsible for holding the list of products,
/// handling user actions (add, delete), and delegating data operations
/// to the [ProductRepository].
class ProductProvider extends ChangeNotifier {
  //instantiate our repository
  final ProductRepository _productRepository;
  final SessionService? _sessionService;

  List<Product> _products = [];
  bool _isInitialized = false;
  bool _loadStarted = false;
  int _listVersion = 0;
  String? _listOwner;
  bool _wasLoggedIn = false;
  bool _mustMoveGuestList = false;
  int _movableGuestProducts = 0;

  VoidCallback? onProductsChanged;

  //public getter for product list.
  //unmodifiable view - UI can't change the list directly.
  UnmodifiableListView<Product> get products => UnmodifiableListView(_products);

  bool get isInitialized => _isInitialized;

  int get movableGuestProducts => _movableGuestProducts;

  ProductProvider({
    required ProductRepository productRepository,
    SessionService? sessionService,
  }) : _productRepository = productRepository,
       _sessionService = sessionService {
    _sessionService?.addListener(_onSessionChanged);
  }

  @override
  void dispose() {
    _sessionService?.removeListener(_onSessionChanged);
    super.dispose();
  }

  Future<void> loadInitialData() async {
    if (_loadStarted) return;
    _loadStarted = true;
    _rememberSession();
    _mustMoveGuestList = _sessionService?.isNewAccount ?? false;
    final version = _listVersion;
    final products = await _productRepository.getAllProducts();
    if (version == _listVersion) _showList(products);
  }

  Future<void> refresh() async {
    if (!_isInitialized || !_wasLoggedIn) return;
    final version = _listVersion;
    await _downloadAccountList();
    await _reload(version);
  }

  void _onSessionChanged() {
    if (!_loadStarted) return;
    final previousOwner = _listOwner;
    final wasLoggedIn = _wasLoggedIn;
    _rememberSession();
    if (_listOwner != previousOwner) {
      _mustMoveGuestList = previousOwner == null && (_sessionService?.isNewAccount ?? false);
      _movableGuestProducts = 0;
      _openList(_switchList());
    } else if (_wasLoggedIn && !wasLoggedIn) {
      _openList(refresh());
    }
  }

  Future<void> _openList(Future<void> opening) async {
    final version = _listVersion;
    final askToMove = _wasLoggedIn && !_mustMoveGuestList;
    try {
      await opening;
      if (!askToMove) return;
      final guestProducts = await _productRepository.getGuestProducts();
      if (version != _listVersion || !_wasLoggedIn) return;
      final accountNames = _products.map(_nameKey).toSet();
      _movableGuestProducts = guestProducts
          .where((product) => !accountNames.contains(_nameKey(product)))
          .length;
      if (_movableGuestProducts > 0) notifyListeners();
    } catch (e, s) {
      log('Could not open the list.', name: 'ProductProvider', error: e, stackTrace: s);
    }
  }

  void _rememberSession() {
    _listOwner = _sessionService?.listOwner;
    _wasLoggedIn = _sessionService?.isLoggedIn ?? false;
  }

  Future<void> _switchList() async {
    final version = ++_listVersion;
    _products = [];
    _isInitialized = false;
    notifyListeners();

    var products = <Product>[];
    try {
      if (_listOwner == null) {
        await _productRepository.clearAccountList();
      } else {
        await _downloadAccountList();
      }
      products = await _productRepository.getAllProducts();
    } catch (e, s) {
      log('Could not switch the list.', name: 'ProductProvider', error: e, stackTrace: s);
    }
    if (version == _listVersion) _showList(products);
  }

  Future<void> _downloadAccountList() async {
    try {
      if (_mustMoveGuestList) {
        await _productRepository.moveGuestListToAccount();
        _mustMoveGuestList = false;
      }
    } catch (e, s) {
      log(
        'Could not move the whole phone list to the new account, will try again.',
        name: 'ProductProvider',
        error: e,
        stackTrace: s,
      );
    }
    try {
      await _productRepository.refreshAccountList();
    } catch (e, s) {
      log(
        'Could not download the account list, using the saved one.',
        name: 'ProductProvider',
        error: e,
        stackTrace: s,
      );
    }
  }

  bool _hasSameProducts(List<Product> products) {
    return listEquals(
      products.map(_contentOf).toList(),
      _products.map(_contentOf).toList(),
    );
  }

  (int?, String, TargetShop?, StoreChain?) _contentOf(Product product) {
    return (product.id, product.name, product.targetShop, product.targetChain);
  }

  void _showList(List<Product> products) {
    _products = products;
    _isInitialized = true;
    notifyListeners();
    onProductsChanged?.call();
  }

  Future<void> addProduct(
    String name, {
    StoreChoice store = const StoreChoice.anywhere(),
  }) async {
    final product = Product(name: _validName(name));
    await _changeList(() => _productRepository.addProduct(product, store: store));
  }

  String _validName(String name) {
    final normalizedName = Product.normalizeName(name);
    if (normalizedName.isEmpty) {
      throw ApiException('Empty product name', code: ApiException.productNameRequired);
    }
    if (_products.any((product) => _nameKey(product) == Product.nameKey(name))) {
      throw ApiException('Duplicate product', code: ApiException.productAlreadyInList);
    }
    return normalizedName;
  }

  String _nameKey(Product product) => Product.nameKey(product.name);

  Future<void> _changeList(Future<void> Function() change) async {
    final version = _listVersion;
    try {
      await change();
    } catch (_) {
      await _reload(version);
      rethrow;
    }
    await _reload(version);
  }

  Future<void> _reload(int version) async {
    final products = await _productRepository.getAllProducts();
    if (version == _listVersion && !_hasSameProducts(products)) _showList(products);
  }

  Future<List<ApiException>> moveGuestProducts() async {
    final version = _listVersion;
    _movableGuestProducts = 0;
    try {
      return await _productRepository.moveGuestListToAccount();
    } finally {
      await _downloadAccountList();
      await _reload(version);
    }
  }

  void keepGuestProductsOnPhone() {
    _movableGuestProducts = 0;
    notifyListeners();
  }

  /// Looks up the crowdsourced category for a product name. If it isn't chosen
  /// yet, the caller should let the user pick one and then call
  /// [addProductWithCategory].
  Future<ProductCategory> lookupCategory(String name) async {
    final validName = _validName(name);
    await _productRepository.checkGuestLimit();
    return _productRepository.getProductCategory(validName);
  }

  Future<List<CategoryOption>> searchCategories(String query) {
    return _productRepository.searchCategories(query);
  }

  Future<List<CategoryOption>> getMainCategories() {
    return _productRepository.getMainCategories();
  }

  /// Submits a category for a previously-uncategorized product, then adds it
  /// via the normal [addProduct] flow.
  Future<void> addProductWithCategory(
    String name,
    String categoryId, {
    StoreChoice store = const StoreChoice.anywhere(),
  }) async {
    await _productRepository.saveProductCategory(_validName(name), categoryId);
    await addProduct(name, store: store);
  }

  Future<void> chooseCategory(String name, String categoryId) async {
    await _productRepository.saveProductCategory(name, categoryId);
    onProductsChanged?.call();
  }

  Future<void> moveProducts(List<Product> products, StoreChoice store) {
    return _changeList(() => _productRepository.moveProducts(products, store));
  }

  Future<List<StoreChain>> getChains() => _productRepository.getChains();

  Future<void> restoreProduct(Product product) async {
    _validName(product.name);
    await _changeList(() => _productRepository.restoreProduct(product));
  }

  Future<void> deleteProduct(int id) {
    return _changeList(() => _productRepository.deleteProduct(id));
  }
}
