import 'package:flutter/material.dart';

abstract final class AppColors {
  static const ink = Color(0xFF22272B);
  static const white = Color(0xFFFFFFFF);
  static const lime = Color(0xFFB7F000);

  static const pinClosest = Color(0xFF26884B);
  static const pinNear = Color(0xFFFFD54A);
  static const pinFar = Color(0xFFC63535);
  static const pinResult = Color(0xFF627078);
  static const pinPicked = Color(0xFF6B4EBA);
}

extension ReadableColor on Color {
  Color readableOn(Brightness background) => background == Brightness.light
      ? this
      : HSLColor.fromColor(this).withLightness(0.75).toColor();
}
