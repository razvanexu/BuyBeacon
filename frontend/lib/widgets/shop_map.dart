import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/theme/dark_map_style.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/utils/pin_icons.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

class ShopPin {
  final String id;
  final LatLng position;
  final PinLook look;
  final bool isSelected;
  final VoidCallback onTap;

  const ShopPin({
    required this.id,
    required this.position,
    required this.look,
    required this.isSelected,
    required this.onTap,
  });
}

class ShopMap extends StatefulWidget {
  final CameraPosition initialCameraPosition;
  final List<ShopPin> pins;
  final MapCreatedCallback onMapCreated;
  final VoidCallback? onLocate;
  final VoidCallback? onMoved;
  final VoidCallback? onTap;
  final bool picking;

  const ShopMap({
    super.key,
    required this.initialCameraPosition,
    required this.pins,
    required this.onMapCreated,
    required this.onLocate,
    this.onMoved,
    this.onTap,
    this.picking = false,
  });

  @override
  State<ShopMap> createState() => _ShopMapState();
}

class _ShopMapState extends State<ShopMap> {
  final Map<int, Offset> _touches = {};
  final Map<String, BitmapDescriptor> _shownIcons = {};
  final Set<PinLook> _failedLooks = {};

  void _onPointerMove(PointerMoveEvent event) {
    final start = _touches[event.pointer];
    if (start == null || (event.position - start).distance <= kTouchSlop) return;
    _touches.remove(event.pointer);
    widget.onMoved?.call();
  }

  @override
  Widget build(BuildContext context) {
    final onLocate = widget.onLocate;
    final colors = Theme.of(context).colorScheme;
    return Stack(
      fit: StackFit.expand,
      children: [
        Listener(
          onPointerDown: (event) => _touches[event.pointer] = event.position,
          onPointerMove: _onPointerMove,
          onPointerUp: (event) => _touches.remove(event.pointer),
          onPointerCancel: (event) => _touches.remove(event.pointer),
          child: GoogleMap(
            initialCameraPosition: widget.initialCameraPosition,
            markers: _markers(MediaQuery.devicePixelRatioOf(context)),
            onMapCreated: widget.onMapCreated,
            style: colors.brightness == Brightness.dark ? darkMapStyle : '',
            onTap: (_) => widget.onTap?.call(),
            myLocationEnabled: onLocate != null,
            myLocationButtonEnabled: false,
            mapToolbarEnabled: !widget.picking,
            rotateGesturesEnabled: !widget.picking,
            tiltGesturesEnabled: !widget.picking,
          ),
        ),
        if (onLocate != null)
          Positioned(
            top: 12,
            right: 12,
            child: Material(
              color: colors.surface,
              elevation: 2,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
                side: BorderSide(color: colors.outline),
              ),
              child: IconButton(
                icon: const Icon(Icons.my_location),
                tooltip: 'Poziția mea',
                onPressed: onLocate,
              ),
            ),
          ),
      ],
    );
  }

  Set<Marker> _markers(double pixelRatio) {
    final missing = <PinLook>{};
    final markers = <Marker>{};
    for (final pin in widget.pins) {
      final drawn = PinIcons.find(pin.look, isSelected: pin.isSelected, pixelRatio: pixelRatio);
      final hasFailed = _failedLooks.contains(pin.look);
      if (drawn == null && !hasFailed) missing.add(pin.look);
      final icon = drawn ?? (hasFailed ? BitmapDescriptor.defaultMarker : _shownIcons[pin.id]);
      if (icon == null) continue;
      _shownIcons[pin.id] = icon;
      markers.add(
        Marker(
          markerId: MarkerId(pin.id),
          position: pin.position,
          icon: icon,
          anchor: PinIcons.anchor,
          zIndexInt: pin.isSelected ? PinTone.values.length : pin.look.tone.index,
          consumeTapEvents: widget.picking,
          onTap: pin.onTap,
        ),
      );
    }
    if (missing.isNotEmpty) unawaited(_loadIcons(missing, pixelRatio));
    return markers;
  }

  Future<void> _loadIcons(Set<PinLook> looks, double pixelRatio) async {
    try {
      await PinIcons.load(looks, pixelRatio);
    } catch (e, s) {
      log('Could not draw the pins.', name: 'ShopMap', error: e, stackTrace: s);
      _failedLooks.addAll(looks);
    }
    if (mounted) setState(() {});
  }
}
