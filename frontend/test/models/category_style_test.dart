import 'package:buy_beacon/models/category_style.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  group('CategoryStyle', () {
    test('finds the style for every category code', () {
      for (final style in CategoryStyle.values) {
        expect(CategoryStyle.fromCode(style.code), style);
      }
    });

    test('uses the generic store style for unknown or missing codes', () {
      expect(CategoryStyle.fromCode('florist'), CategoryStyle.store);
      expect(CategoryStyle.fromCode(null), CategoryStyle.store);
    });

    test('every category has its own notification id', () {
      final ids = CategoryStyle.values.map((style) => style.notificationId).toSet();

      expect(ids, hasLength(CategoryStyle.values.length));
    });

    test('category colours never reuse the distance colours', () {
      final hues = CategoryStyle.values.map((style) => style.markerHue);

      expect(hues, isNot(contains(BitmapDescriptor.hueYellow)));
      expect(hues, isNot(contains(BitmapDescriptor.hueRed)));
    });
  });
}
