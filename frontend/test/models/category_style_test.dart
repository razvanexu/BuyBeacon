import 'dart:io';

import 'package:buy_beacon/models/category_style.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

void main() {
  group('CategoryStyle', () {
    test('finds the style of each main category and of its subcategories', () {
      for (final style in CategoryStyle.values.where((style) => style != CategoryStyle.other)) {
        expect(CategoryStyle.fromCategoryId(style.categoryId), style);
        expect(CategoryStyle.fromCategoryId('${style.categoryId}-9-1'), style);
      }
    });

    test('pharmacy wins over beauty only for its own categories', () {
      expect(CategoryStyle.fromCategoryId('hb-1-16-2'), CategoryStyle.pharmacy);
      expect(CategoryStyle.fromCategoryId('hb-1-160'), CategoryStyle.beauty);
      expect(CategoryStyle.fromCategoryId('hb-1'), CategoryStyle.beauty);
    });

    test('uses the other style for unknown or missing categories', () {
      expect(CategoryStyle.fromCategoryId('me-3'), CategoryStyle.other);
      expect(CategoryStyle.fromCategoryId('lb-1'), CategoryStyle.other);
      expect(CategoryStyle.fromCategoryId(null), CategoryStyle.other);
    });

    test('each category has its own flat notification icon in the app', () {
      final shapes = <String>{};
      for (final style in CategoryStyle.values) {
        final file = File('android/app/src/main/res/drawable/${style.notificationIcon}.xml');
        final icon = file.readAsStringSync();

        expect(icon, isNot(contains('?attr/')));
        shapes.add(RegExp('pathData="([^"]+)"').firstMatch(icon)!.group(1)!);
      }
      expect(shapes, hasLength(CategoryStyle.values.length));
    });

    test('category colours never reuse the distance colours', () {
      final hues = CategoryStyle.values.map((style) => style.markerHue);

      expect(hues, isNot(contains(BitmapDescriptor.hueYellow)));
      expect(hues, isNot(contains(BitmapDescriptor.hueRed)));
    });
  });
}
