import 'dart:convert';

import 'package:buy_beacon/models/product.dart';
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

  void _check(String operation, http.Response response, int expectedStatus) {
    if (response.statusCode != expectedStatus) {
      throw ApiException.fromResponse(operation, response);
    }
  }

  Map<String, String> _headers(String token) {
    return {'Content-Type': 'application/json', 'Authorization': 'Bearer $token'};
  }

  Product _toProduct(Map<String, dynamic> item) {
    return Product(id: item['id'] as int, name: item['name'] as String);
  }

  Uri _url(String path) => Uri.parse('${ApiService.baseUrl}$path');
}
