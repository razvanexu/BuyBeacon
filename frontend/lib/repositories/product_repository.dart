import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:buy_beacon/services/session_service.dart';

class ProductRepository {
  final DatabaseService _databaseService;
  final ApiService _apiService;
  final SessionService? _sessionService;
  final Map<String, String> _categoryCache = {};

  static const Duration _categoryLookupTimeout = Duration(seconds: 5);

  ProductRepository({
    DatabaseService? databaseService,
    ApiService? apiService,
    SessionService? sessionService,
  })
    : _databaseService = databaseService ?? DatabaseService(),
      _apiService = apiService ?? ApiService(),
      _sessionService = sessionService;

  Future<List<Product>> getAllProducts() {
    return _databaseService.getProducts();
  }

  Future<void> addProduct(Product product) {
    return _databaseService.addProduct(product);
  }

  Future<void> deleteProduct(int id) {
    return _databaseService.deleteProduct(id);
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
