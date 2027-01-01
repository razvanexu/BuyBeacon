import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/theme/app_theme.dart';
import 'package:buy_beacon/theme/dark_map_style.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/utils/pin_icons.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:google_maps_flutter_platform_interface/google_maps_flutter_platform_interface.dart';

import '../screens/fake_maps.dart';

void main() {
  testWidgets('the map is dark only in the dark theme', (tester) async {
    final platform = GoogleMapsFlutterPlatform.instance;
    addTearDown(() => GoogleMapsFlutterPlatform.instance = platform);
    final maps = FakeMaps();
    GoogleMapsFlutterPlatform.instance = maps;
    for (final (theme, style) in [(AppTheme.dark, darkMapStyle), (AppTheme.light, '')]) {
      await tester.pumpWidget(
        MaterialApp(
          theme: theme,
          home: ShopMap(
            initialCameraPosition: const CameraPosition(target: LatLng(44, 26)),
            pins: const [],
            onMapCreated: (_) {},
            onLocate: null,
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(maps.style, style);
    }
  });

  testWidgets('a pin keeps its old look until the new one is drawn', (tester) async {
    final platform = GoogleMapsFlutterPlatform.instance;
    addTearDown(() => GoogleMapsFlutterPlatform.instance = platform);
    GoogleMapsFlutterPlatform.instance = FakeMaps();
    const near = (category: CategoryStyle.pets, tone: PinTone.near);
    const closest = (category: CategoryStyle.pets, tone: PinTone.closest);

    Future<Marker> show(PinLook look) async {
      await tester.pumpWidget(
        MaterialApp(
          home: ShopMap(
            initialCameraPosition: const CameraPosition(target: LatLng(44, 26)),
            pins: [
              ShopPin(
                id: 'a',
                position: const LatLng(44, 26),
                look: look,
                isSelected: false,
                onTap: () {},
              ),
            ],
            onMapCreated: (_) {},
            onLocate: null,
          ),
        ),
      );
      return tester.widget<GoogleMap>(find.byType(GoogleMap)).markers.single;
    }

    final pixelRatio = tester.view.devicePixelRatio;
    await tester.runAsync(() => PinIcons.load({near}, pixelRatio));
    final before = await show(near);
    final changing = await show(closest);
    expect(changing.icon, same(before.icon));

    await tester.runAsync(() => PinIcons.load({closest}, pixelRatio));
    final after = await show(closest);
    expect(after.icon, isNot(same(before.icon)));
  });
}
