import 'package:flutter/material.dart';

enum CategoryStyle {
  food('fb', Color(0xFF2E7D32), Icons.shopping_cart),
  pharmacy('hb-1-16', Color(0xFF00838F), Icons.local_pharmacy),
  beauty('hb', Color(0xFFC2185B), Icons.spa),
  home('hg', Color(0xFF0277BD), Icons.home_filled),
  hardware('ha', Color(0xFF6A1B9A), Icons.construction),
  electronics('el', Color(0xFF283593), Icons.devices),
  clothing('aa', Color(0xFFC2185B), Icons.checkroom),
  stationery('os', Color(0xFF00838F), Icons.edit),
  books('me-1', Color(0xFF0277BD), Icons.menu_book),
  toys('tg', Color(0xFFC2185B), Icons.extension),
  baby('bt', Color(0xFF00838F), Icons.stroller),
  pets('ap', Color(0xFF6A1B9A), Icons.pets),
  sport('sg', Color(0xFF283593), Icons.sports_soccer),
  furniture('fr', Color(0xFF6A1B9A), Icons.chair),
  auto('vp', Color(0xFF283593), Icons.directions_car),
  other('', Color(0xFF0277BD), Icons.store);

  const CategoryStyle(this.categoryId, this.color, this.icon);

  final String categoryId;
  final Color color;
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
