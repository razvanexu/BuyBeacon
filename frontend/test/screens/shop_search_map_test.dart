import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/screens/shop_search_map.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  test('same-name shops are sorted from the user and retain their identities', () {
    ShopLocation shop(String id, double lat) =>
        ShopLocation(shopId: id, name: 'Lidl', latitude: lat, longitude: 26, products: []);
    final shops = [shop('a', 44.02), shop('b', 44.001)];
    final rows = shopsByDistance(shops, const LatLng(44, 26));
    expect(rows.first.shop.shopId, 'b');
    expect(shopDistanceLabel(rows.first.meters, fromUser: true), '111 m de tine');
    expect(shopDistanceLabel(rows.last.meters, fromUser: true), '2,22 km de tine');
    expect(shopsByDistance(shops, const LatLng(44.021, 26)).first.shop.shopId, 'a');
    expect(shops.first.shopId, 'a');
  });

  test('without GPS the label identifies the search center', () {
    expect(shopDistanceLabel(320, fromUser: false), '320 m de centrul căutării');
  });

  testWidgets('main and picker maps both show user location and recenter controls', (tester) async {
    await tester.pumpWidget(const SizedBox());
    final context = tester.element(find.byType(SizedBox));
    for (final picking in [true, false]) {
      final map =
          ShopMap(
                initialCameraPosition: const CameraPosition(target: LatLng(44, 26)),
                locationAvailable: true,
                picking: picking,
                markers: const {},
                onMapCreated: (_) {},
              ).build(context)
              as GoogleMap;
      expect(map.myLocationEnabled, isTrue);
      expect(map.myLocationButtonEnabled, isTrue);
    }
  });
}
