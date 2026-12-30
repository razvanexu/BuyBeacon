import 'dart:async';
import 'dart:convert';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/shop_location.dart';

class ApiService {
  //singleton instance
  static final ApiService _instance = ApiService._internal();

  factory ApiService() => _instance;

  ApiService._internal();

  // The Spring Boot backend's base URL. Override at build/run time with
  // --dart-define=API_BASE_URL=http://<your-machine-ip>:8080 instead of
  // editing this default (e.g. 10.0.2.2 is the Android emulator's alias
  // for the host machine's localhost; a physical device needs the host's
  // LAN IP).
  static const String baseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://192.168.0.180:8080',
  );

  Future<List<ShopLocation>> findShops(
    List<Product> products, {
    double? latitude,
    double? longitude,
    String? token,
    String? guestId,
  }) async {
    if (products.isEmpty) {
      log('findShops called with no products. Returning empty list.', name: 'ApiService');
      return [];
    }
    final productNames = [
      for (final product in products)
        if (product.targetChain == null) product.name,
    ];
    final chainIds = {for (final product in products) ?product.targetChain?.id}.toList();

    return _requestShops(
      'findShops',
      '/api/shops/find',
      {
        'products': productNames,
        if (chainIds.isNotEmpty) 'chains': chainIds,
        'latitude': ?latitude,
        'longitude': ?longitude,
      },
      timeout: const Duration(seconds: 30),
      token: token,
      guestId: guestId,
    );
  }

  Future<StockAnswer> findStock(
    List<Product> products, {
    double? latitude,
    double? longitude,
    String? token,
    String? guestId,
  }) async {
    final names = {for (final product in products) product.name};
    final shops = await _requestShops(
      'findStock',
      '/api/shops/stock',
      {
        'products': names.toList(),
        'shopIds': {for (final product in products) ?product.targetShop?.shopId}.toList(),
        'latitude': ?latitude,
        'longitude': ?longitude,
      },
      timeout: const Duration(seconds: 10),
      token: token,
      guestId: guestId,
    );
    return StockAnswer(products: names, shops: shops);
  }

  Future<List<ShopLocation>> _requestShops(
    String operation,
    String path,
    Map<String, Object> request, {
    required Duration timeout,
    String? token,
    String? guestId,
  }) async {
    final url = Uri.parse('$baseUrl$path');
    final body = jsonEncode(request);

    log('Sending POST ${url.path}.', name: 'ApiService');
    if (kDebugMode) {
      log('  Body: $body', name: 'ApiService');
    }

    try {
      final response = await http
          .post(
            url,
            headers: {
              'Content-type': 'application/json',
              if (token != null) 'Authorization': 'Bearer $token',
              'X-Guest-Id': ?guestId,
            },
            body: body,
          )
          .timeout(timeout);

      log(
        'Received HTTP Response: ${response.statusCode}',
        name: 'ApiService',
      );
      if (kDebugMode) {
        log('  Body: ${response.body}', name: 'ApiService');
      }

      if (response.statusCode == 200) {
        //if success code, parse json
        try {
          final List<dynamic> decodedJson = jsonDecode(response.body);
          log(
            'Received successful response with ${decodedJson.length} locations.',
            name: 'ApiService',
          );

          final locations = decodedJson
              .map((json) {
                try {
                  return ShopLocation.fromMap(json);
                } catch (e, stackTrace) {
                  log(
                    'Error parsing a single ShopLocation object: $json',
                    name: 'ApiService',
                    error: e,
                    stackTrace: stackTrace,
                  );
                  return null;
                }
              })
              .where((location) => location != null)
              .cast<ShopLocation>()
              .toList();

          log('Successfully parsed ${locations.length} locations.', name: 'ApiService');
          return locations;
        } catch (e, stackTrace) {
          log(
            'Error decoding or parsing the JSON response body.',
            name: 'ApiService',
            error: e,
            stackTrace: stackTrace,
          );
          rethrow;
        }
      } else {
        log(
          'API request failed with status: ${response.statusCode}.',
          name: 'ApiService',
          error: 'Response body: ${response.body}',
        );
        throw ApiException.fromResponse(operation, response);
      }
    } on TimeoutException catch (e, stackTrace) {
      log(
        'The request to the backend timed out.',
        error: e,
        stackTrace: stackTrace,
        name: 'ApiService',
      );
      rethrow;
    } catch (e, stackTrace) {
      log(
        'An exception occurred calling $operation API.',
        error: e,
        stackTrace: stackTrace,
      );
      rethrow;
    }
  }

  Future<int> getMaxGuestProducts() async {
    final url = Uri.parse('$baseUrl/api/limits');
    final response = await http.get(url).timeout(const Duration(seconds: 5));
    if (response.statusCode != 200) {
      throw ApiException.fromResponse('getMaxGuestProducts', response);
    }
    final decoded = jsonDecode(response.body) as Map<String, dynamic>;
    return decoded['maxProducts'] as int;
  }

  /// Looks up the crowdsourced category for a product. The result has no id if
  /// the product has no exact category yet (i.e. the user should pick one, saved
  /// via [saveProductCategory]).
  Future<ProductCategory> getProductCategory(String product, {String? token}) async {
    final url = Uri.parse(
      '$baseUrl/api/products/category',
    ).replace(queryParameters: {'product': product});

    log('Sending GET ${url.path} for product "$product".', name: 'ApiService');

    final response = await http
        .get(url, headers: {if (token != null) 'Authorization': 'Bearer $token'})
        .timeout(const Duration(seconds: 30));

    if (response.statusCode != 200) {
      throw ApiException.fromResponse('getProductCategory', response);
    }

    return ProductCategory.fromMap(
      jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>,
    );
  }

  Future<void> saveProductCategory(String product, String categoryId, {String? token}) async {
    final url = Uri.parse('$baseUrl/api/products/category');
    final body = jsonEncode({'product': product, 'categoryId': categoryId});

    log('Sending POST ${url.path} for product "$product" -> "$categoryId".', name: 'ApiService');

    final response = await http
        .post(
          url,
          headers: {
            'Content-type': 'application/json',
            if (token != null) 'Authorization': 'Bearer $token',
          },
          body: body,
        )
        .timeout(const Duration(seconds: 30));

    if (response.statusCode != 200) {
      throw ApiException.fromResponse('saveProductCategory', response);
    }
  }

  Future<List<CategoryOption>> searchCategories(String query) {
    final url = Uri.parse(
      '$baseUrl/api/taxonomy/search',
    ).replace(queryParameters: {'q': query});
    return _getCategories('searchCategories', url);
  }

  Future<List<CategoryOption>> getMainCategories() {
    return _getCategories(
      'getMainCategories',
      Uri.parse('$baseUrl/api/taxonomy/main-categories'),
    );
  }

  Future<List<CategoryOption>> _getCategories(String operation, Uri url) async {
    log('Sending GET ${url.path}.', name: 'ApiService');

    final response = await http.get(url).timeout(const Duration(seconds: 10));

    if (response.statusCode != 200) {
      throw ApiException.fromResponse(operation, response);
    }

    final decoded = jsonDecode(utf8.decode(response.bodyBytes)) as List<dynamic>;
    return decoded
        .map((json) => CategoryOption.fromMap(json as Map<String, dynamic>))
        .toList();
  }
}
