import 'dart:ui';

import 'package:google_maps_flutter/google_maps_flutter.dart';

enum CategoryStyle {
  food('fb', BitmapDescriptor.hueGreen, Color(0xFF2E7D32)),
  pharmacy('hb-1-16', BitmapDescriptor.hueCyan, Color(0xFF00838F)),
  beauty('hb', BitmapDescriptor.hueMagenta, Color(0xFFC2185B)),
  home('hg', BitmapDescriptor.hueAzure, Color(0xFF0277BD)),
  hardware('ha', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A)),
  electronics('el', BitmapDescriptor.hueBlue, Color(0xFF283593)),
  clothing('aa', BitmapDescriptor.hueMagenta, Color(0xFFC2185B)),
  stationery('os', BitmapDescriptor.hueCyan, Color(0xFF00838F)),
  books('me-1', BitmapDescriptor.hueAzure, Color(0xFF0277BD)),
  toys('tg', BitmapDescriptor.hueMagenta, Color(0xFFC2185B)),
  baby('bt', BitmapDescriptor.hueCyan, Color(0xFF00838F)),
  pets('ap', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A)),
  sport('sg', BitmapDescriptor.hueBlue, Color(0xFF283593)),
  furniture('fr', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A)),
  auto('vp', BitmapDescriptor.hueBlue, Color(0xFF283593)),
  other('', BitmapDescriptor.hueAzure, Color(0xFF0277BD));

  const CategoryStyle(this.categoryId, this.markerHue, this.notificationColor);

  final String categoryId;
  final double markerHue;
  final Color notificationColor;

  String get notificationIcon => 'ic_category_$name';

  static CategoryStyle fromCategoryId(String? id) {
    var best = other;
    for (final style in values) {
      final matches = id == style.categoryId || (id?.startsWith('${style.categoryId}-') ?? false);
      if (matches && style.categoryId.length > best.categoryId.length) best = style;
    }
    return best;
  }
}
