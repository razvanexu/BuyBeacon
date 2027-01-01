import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

enum CategoryStyle {
  food('fb', BitmapDescriptor.hueGreen, Color(0xFF2E7D32), Icons.shopping_cart),
  pharmacy('hb-1-16', BitmapDescriptor.hueCyan, Color(0xFF00838F), Icons.local_pharmacy),
  beauty('hb', BitmapDescriptor.hueMagenta, Color(0xFFC2185B), Icons.spa),
  home('hg', BitmapDescriptor.hueAzure, Color(0xFF0277BD), Icons.home_filled),
  hardware('ha', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A), Icons.construction),
  electronics('el', BitmapDescriptor.hueBlue, Color(0xFF283593), Icons.devices),
  clothing('aa', BitmapDescriptor.hueMagenta, Color(0xFFC2185B), Icons.checkroom),
  stationery('os', BitmapDescriptor.hueCyan, Color(0xFF00838F), Icons.edit),
  books('me-1', BitmapDescriptor.hueAzure, Color(0xFF0277BD), Icons.menu_book),
  toys('tg', BitmapDescriptor.hueMagenta, Color(0xFFC2185B), Icons.extension),
  baby('bt', BitmapDescriptor.hueCyan, Color(0xFF00838F), Icons.stroller),
  pets('ap', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A), Icons.pets),
  sport('sg', BitmapDescriptor.hueBlue, Color(0xFF283593), Icons.sports_soccer),
  furniture('fr', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A), Icons.chair),
  auto('vp', BitmapDescriptor.hueBlue, Color(0xFF283593), Icons.directions_car),
  other('', BitmapDescriptor.hueAzure, Color(0xFF0277BD), Icons.store);

  const CategoryStyle(this.categoryId, this.markerHue, this.notificationColor, this.icon);

  final String categoryId;
  final double markerHue;
  final Color notificationColor;
  final IconData icon;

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
