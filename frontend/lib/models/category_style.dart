import 'dart:ui';

import 'package:google_maps_flutter/google_maps_flutter.dart';

enum CategoryStyle {
  supermarket('supermarket', BitmapDescriptor.hueGreen, Color(0xFF2E7D32), 7101),
  hardwareStore('hardware_store', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A), 7102),
  pharmacy('pharmacy', BitmapDescriptor.hueCyan, Color(0xFF00838F), 7103),
  electronicsStore('electronics_store', BitmapDescriptor.hueBlue, Color(0xFF283593), 7104),
  clothingStore('clothing_store', BitmapDescriptor.hueMagenta, Color(0xFFC2185B), 7105),
  petStore('pet_store', BitmapDescriptor.hueViolet, Color(0xFF6A1B9A), 7106),
  bookStore('book_store', BitmapDescriptor.hueAzure, Color(0xFF0277BD), 7107),
  store('store', BitmapDescriptor.hueAzure, Color(0xFF0277BD), 7108);

  const CategoryStyle(this.code, this.markerHue, this.notificationColor, this.notificationId);

  final String code;
  final double markerHue;
  final Color notificationColor;
  final int notificationId;

  static CategoryStyle fromCode(String? code) {
    return values.firstWhere((style) => style.code == code, orElse: () => store);
  }
}
