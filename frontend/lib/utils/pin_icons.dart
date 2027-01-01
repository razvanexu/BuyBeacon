import 'dart:ui' as ui;

import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:flutter/painting.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

typedef _IconKey = ({PinLook look, bool isSelected, double pixelRatio});

abstract final class PinIcons {
  static const double _radius = 17;
  static const double _height = 42;
  static const double _margin = 4;
  static const double _iconSize = 20;
  static const double _selectedScale = 1.3;

  static const Offset anchor = Offset(0.5, (_margin + _height) / (_height + _margin * 2));

  static final Map<_IconKey, BitmapDescriptor> _icons = {};
  static final Map<_IconKey, Future<void>> _drawings = {};

  static BitmapDescriptor? find(
    PinLook look, {
    required bool isSelected,
    required double pixelRatio,
  }) => _icons[(look: look, isSelected: isSelected, pixelRatio: pixelRatio)];

  static Future<void> load(Set<PinLook> looks, double pixelRatio) => Future.wait([
    for (final look in looks)
      for (final isSelected in [false, true])
        _load((look: look, isSelected: isSelected, pixelRatio: pixelRatio)),
  ]);

  static Future<void> _load(_IconKey key) {
    if (_icons.containsKey(key)) return Future.value();
    return _drawings[key] ??= _draw(key).whenComplete(() {
      _drawings.remove(key);
    });
  }

  static Future<void> _draw(_IconKey key) async {
    final scale = key.pixelRatio * (key.isSelected ? _selectedScale : 1);
    final recorder = ui.PictureRecorder();
    final canvas = Canvas(recorder)..scale(scale);
    _paint(canvas, key.look, isSelected: key.isSelected);
    final picture = recorder.endRecording();
    final image = await picture.toImage(
      ((_radius + _margin) * 2 * scale).ceil(),
      ((_height + _margin * 2) * scale).ceil(),
    );
    final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
    picture.dispose();
    image.dispose();
    _icons[key] = BitmapDescriptor.bytes(
      bytes!.buffer.asUint8List(),
      imagePixelRatio: key.pixelRatio,
    );
  }

  static void _paint(Canvas canvas, PinLook look, {required bool isSelected}) {
    const center = Offset(_radius + _margin, _radius + _margin);
    const tip = Offset(_radius + _margin, _height + _margin);
    final shape = Path()
      ..moveTo(tip.dx, tip.dy)
      ..cubicTo(
        tip.dx - 4,
        tip.dy - 7,
        center.dx - _radius,
        center.dy + _radius * 0.8,
        center.dx - _radius,
        center.dy,
      )
      ..arcToPoint(Offset(center.dx + _radius, center.dy), radius: const Radius.circular(_radius))
      ..cubicTo(
        center.dx + _radius,
        center.dy + _radius * 0.8,
        tip.dx + 4,
        tip.dy - 7,
        tip.dx,
        tip.dy,
      )
      ..close();
    Paint border(Color color, double width) => Paint()
      ..color = color
      ..style = PaintingStyle.stroke
      ..strokeJoin = StrokeJoin.round
      ..strokeWidth = width;
    if (isSelected) canvas.drawPath(shape, border(AppColors.ink, 7));
    canvas
      ..drawPath(shape, border(AppColors.surface, isSelected ? 4 : 3))
      ..drawPath(shape, Paint()..color = look.tone.color);

    final icon = look.category.icon;
    final painter = TextPainter(
      text: TextSpan(
        text: String.fromCharCode(icon.codePoint),
        style: TextStyle(
          fontFamily: icon.fontFamily,
          package: icon.fontPackage,
          fontSize: _iconSize,
          color: look.tone.iconColor,
        ),
      ),
      textDirection: TextDirection.ltr,
    )..layout();
    painter
      ..paint(canvas, center - Offset(painter.width / 2, painter.height / 2))
      ..dispose();
  }
}
