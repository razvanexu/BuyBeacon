import 'dart:convert';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:http/http.dart' as http;

class AccountListApiService {
  static const Duration _timeout = Duration(seconds: 15);
  static const String _path = '/api/me/list';

  Future<List<Product>> getProducts(String token) async {
    final response = await http.get(_url(_path), headers: _headers(token)).timeout(_timeout);
    _check('getProducts', response, 200);
    final items = jsonDecode(utf8.decode(response.bodyBytes)) as List<dynamic>;
    return items.map((item) => _toProduct(item as Map<String, dynamic>)).toList();
  }

  Future<Product> addProduct(String token, String name) async {
    final response = await http
        .post(_url(_path), headers: _headers(token), body: jsonEncode({'name': name}))
        .timeout(_timeout);
    _check('addProduct', response, 201);
    return _toProduct(jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>);
  }

  Future<void> deleteProduct(String token, int id) async {
    final response = await http
        .delete(_url('$_path/$id'), headers: _headers(token))
        .timeout(_timeout);
    _check('deleteProduct', response, 204);
  }

  Future<Product> setTargetShop(String token, int id, String? shopId) async {
    final url = _url('$_path/$id/target-shop');
    final request = shopId == null
        ? http.delete(url, headers: _headers(token))
        : http.put(url, headers: _headers(token), body: jsonEncode({'shopId': shopId}));
    final response = await request.timeout(_timeout);
    _check('setTargetShop', response, 200);
    return _toProduct(jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>);
  }

  Future<Product> setTargetChain(String token, int id, String? chainId) async {
    final url = _url('$_path/$id/target-chain');
    final request = chainId == null
        ? http.delete(url, headers: _headers(token))
        : http.put(url, headers: _headers(token), body: jsonEncode({'chainId': chainId}));
    final response = await request.timeout(_timeout);
    _check('setTargetChain', response, 200);
    return _toProduct(jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>);
  }

  Future<List<StoreChain>> getChains(String token) async {
    final response = await http
        .get(_url('/api/chains'), headers: _headers(token))
        .timeout(_timeout);
    _check('getChains', response, 200);
    final chains = jsonDecode(utf8.decode(response.bodyBytes)) as List<dynamic>;
    return chains.map((chain) => StoreChain.fromJson(chain as Map<String, dynamic>)!).toList();
  }

  void _check(String operation, http.Response response, int expectedStatus) {
    if (response.statusCode != expectedStatus) {
      throw ApiException.fromResponse(operation, response);
    }
  }

  Map<String, String> _headers(String token) {
    return {'Content-Type': 'application/json', 'Authorization': 'Bearer $token'};
  }

  Product _toProduct(Map<String, dynamic> item) {
    return Product(
      id: item['id'] as int,
      name: item['name'] as String,
      targetShop: TargetShop.fromJson(item['targetShop'] as Map<String, dynamic>?),
      targetChain: StoreChain.fromJson(item['targetChain'] as Map<String, dynamic>?),
    );
  }

  Uri _url(String path) => Uri.parse('${ApiService.baseUrl}$path');
}
