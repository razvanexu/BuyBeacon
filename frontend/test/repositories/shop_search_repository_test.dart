import 'dart:convert';

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/repositories/shop_search_repository.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mockito/mockito.dart';

import '../orchestrators/shopping_orchestrator_test.mocks.dart' show MockLocationService;
import 'product_repository_test.mocks.dart' show MockSessionService;

void main() {
  late MockSessionService session;
  late MockLocationService location;
  late ShopSearchRepository repository;
  late Map<String, dynamic> body;

  setUp(() {
    session = MockSessionService();
    location = MockLocationService();
    when(session.token).thenReturn('abc');
    repository = ShopSearchRepository(session, location);
  });

  Future<ShopResults> search({String? city, LatLngBounds? bounds, int status = 200}) {
    return http.runWithClient(
      () => repository.search(' Mircea ', city: city, bounds: bounds),
      () => MockClient((request) async {
        expect(request.url.path, '/api/shops/search');
        expect(request.headers['Authorization'], 'Bearer abc');
        body = jsonDecode(request.body) as Map<String, dynamic>;
        if (status != 200) return http.Response('{"code":"CITY_NOT_FOUND"}', status);
        return http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'latitude': 44,
              'longitude': 26,
              if (city != null) 'radiusMeters': 17580,
              'shops': [
                for (final id in ['osm:node:1', 'osm:node:2'])
                  {
                    'shopId': id,
                    'storeName': 'Măcelăria Mircea',
                    'latitude': 44,
                    'longitude': 26,
                    'products': [],
                  },
              ],
            }),
          ),
          200,
        );
      }),
    );
  }

  test('nearby reuses a recent location from the main map', () async {
    when(location.userLocation).thenReturn(
      AppLocation(
        latitude: 45,
        longitude: 25,
        accuracy: 5,
        isMoving: false,
        timestamp: DateTime.now(),
      ),
    );
    await search();
    expect(body, {'name': 'Mircea', 'latitude': 45, 'longitude': 25});
    verifyNever(location.getCurrentLocation());
  });

  test('nearby includes GPS and preserves branch identities and diacritics', () async {
    when(location.userLocation).thenReturn(null);
    when(location.getCurrentLocation()).thenAnswer(
      (_) async => const AppLocation(latitude: 44, longitude: 26, accuracy: 5, isMoving: false),
    );
    final result = await search();
    expect(body, {'name': 'Mircea', 'latitude': 44, 'longitude': 26});
    expect(result.shops.first.name, 'Măcelăria Mircea');
    expect(result.shops.map((s) => s.shopId), ['osm:node:1', 'osm:node:2']);
  });

  test('city and viewport do not require GPS', () async {
    final result = await search(city: ' Brașov ');
    expect(result.radiusMeters, 17580);
    expect(body, {'name': 'Mircea', 'city': 'Brașov'});
    await search(
      bounds: LatLngBounds(southwest: const LatLng(44, 26), northeast: const LatLng(44.1, 26.1)),
    );
    expect(body, {'name': 'Mircea', 'south': 44, 'west': 26, 'north': 44.1, 'east': 26.1});
    verifyNever(location.getCurrentLocation());
  });

  test('missing city is distinct from an empty shop search', () async {
    await expectLater(
      search(city: 'Unknown', status: 404),
      throwsA(isA<ApiException>().having((e) => e.code, 'code', 'CITY_NOT_FOUND')),
    );
  });
}
