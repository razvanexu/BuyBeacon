import 'dart:collection';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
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

  VoidCallback? onProductsChanged;

  //public getter for product list.
  //unmodifiable view - UI can't change the list directly.
  UnmodifiableListView<Product> get products => UnmodifiableListView(_products);

  bool get isInitialized => _isInitialized;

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
    final version = _listVersion;
    final products = await _productRepository.getAllProducts();
    if (version == _listVersion) _showList(products);
  }

  Future<void> refresh() async {
    if (!_isInitialized || !_wasLoggedIn) return;
    final version = _listVersion;
    await _downloadAccountList();
    final products = await _productRepository.getAllProducts();
    if (version != _listVersion || _hasSameProducts(products)) return;
    _showList(products);
  }

  void _onSessionChanged() {
    if (!_loadStarted) return;
    final previousOwner = _listOwner;
    final wasLoggedIn = _wasLoggedIn;
    _rememberSession();
    if (_listOwner != previousOwner) {
      _mustMoveGuestList = previousOwner == null && (_sessionService?.isNewAccount ?? false);
      _switchList();
    } else if (_wasLoggedIn && !wasLoggedIn) {
      refresh();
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
      products.map((product) => (product.id, product.name)).toList(),
      _products.map((product) => (product.id, product.name)).toList(),
    );
  }

  void _showList(List<Product> products) {
    _products = products;
    _isInitialized = true;
    notifyListeners();
    onProductsChanged?.call();
  }

  Future<void> addProduct(String name) async {
    final normalizedName = Product.normalizeName(name);
    if (normalizedName.isEmpty) {
      return;
    }

    final isDuplicate = _products.any(
      (p) => Product.normalizeName(p.name.toLowerCase()) == normalizedName.toLowerCase(),
    );

    if (isDuplicate) {
      log('Product "$name" (normalized: "$normalizedName") already exists in the list.');
      return;
    }
    final version = _listVersion;
    try {
      final newProduct = Product(name: normalizedName.trim());
      await _productRepository.addProduct(newProduct);
      final products = await _productRepository.getAllProducts();
      if (version == _listVersion) _showList(products);
    } catch (e, s) {
      log(
        'Error in addProduct.',
        name: 'ProductProvider',
        error: e,
        stackTrace: s,
      );
    }
  }

  /// Looks up the crowdsourced category for a product name. Returns null if
  /// the product isn't categorized yet — the caller should prompt the user
  /// with [getCategoryOptions] and then call [addProductWithCategory].
  Future<String?> lookupCategory(String name) {
    return _productRepository.getProductCategory(name);
  }

  /// The fixed, closed list of categories a user can pick from when a
  /// product isn't categorized yet.
  Future<List<CategoryOption>> getCategoryOptions() {
    return _productRepository.getCategoryOptions();
  }

  /// Submits a category for a previously-uncategorized product, then adds it
  /// via the normal [addProduct] flow.
  Future<void> addProductWithCategory(String name, String category) async {
    await _productRepository.saveProductCategory(name, category);
    await addProduct(name);
  }

  Future<void> deleteProduct(int id) async {
    final version = _listVersion;
    try {
      await _productRepository.deleteProduct(id);
      log('Deleted product with id: $id', name: 'ProductProvider');
      final products = await _productRepository.getAllProducts();
      if (version == _listVersion) _showList(products);
    } catch (e, s) {
      log(
        'Error in deleteProduct.',
        name: 'ProductProvider',
        error: e,
        stackTrace: s,
      );
    }
  }
}
