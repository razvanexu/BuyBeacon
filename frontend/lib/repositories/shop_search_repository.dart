import 'dart:convert';

import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/location_unavailable_exception.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:http/http.dart' as http;

typedef ShopResults = ({LatLng center, int? radiusMeters, List<ShopLocation> shops});

class ShopSearchRepository {
  final SessionService session;
  final LocationService location;

  ShopSearchRepository(this.session, this.location);

  Future<ShopResults> search(String name, {String? city, LatLngBounds? bounds}) async {
    final token = session.token;
    if (token == null) throw ApiException('Login required', code: ApiException.loginRequired);
    final body = <String, Object>{'name': name.trim()};
    if (bounds != null) {
      body.addAll({
        'south': bounds.southwest.latitude,
        'west': bounds.southwest.longitude,
        'north': bounds.northeast.latitude,
        'east': bounds.northeast.longitude,
      });
    } else if (city != null) {
      body['city'] = city.trim();
    } else {
      final cached = location.userLocation;
      final timestamp = cached?.timestamp;
      final fresh =
          timestamp != null && DateTime.now().difference(timestamp) < const Duration(minutes: 1);
      final fix = fresh ? cached : await location.getCurrentLocation() ?? cached;
      if (fix == null) throw const LocationUnavailableException();
      body.addAll({'latitude': fix.latitude, 'longitude': fix.longitude});
    }
    final response = await http
        .post(
          Uri.parse('${ApiService.baseUrl}/api/shops/search'),
          headers: {'Authorization': 'Bearer $token', 'Content-Type': 'application/json'},
          body: jsonEncode(body),
        )
        .timeout(const Duration(seconds: 45));
    if (response.statusCode != 200) {
      if (response.statusCode == 401) await session.expire(token);
      throw ApiException.fromResponse('shop search', response);
    }
    final data = jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    return (
      radiusMeters: data['radiusMeters'] as int?,
      center: LatLng((data['latitude'] as num).toDouble(), (data['longitude'] as num).toDouble()),
      shops: (data['shops'] as List)
          .cast<Map<String, dynamic>>()
          .map(ShopLocation.fromMap)
          .toList(),
    );
  }
}
