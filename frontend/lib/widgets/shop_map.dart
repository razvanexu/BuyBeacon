import 'dart:async';

import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/utils/pin_icons.dart';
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
  @override
  Widget build(BuildContext context) {
    final onLocate = widget.onLocate;
    return Stack(
      fit: StackFit.expand,
      children: [
        Listener(
          onPointerMove: (_) => widget.onMoved?.call(),
          child: GoogleMap(
            initialCameraPosition: widget.initialCameraPosition,
            markers: _markers(MediaQuery.devicePixelRatioOf(context)),
            onMapCreated: widget.onMapCreated,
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
              color: Theme.of(context).colorScheme.surface,
              elevation: 2,
              borderRadius: BorderRadius.circular(8),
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
      final icon = PinIcons.find(pin.look, isSelected: pin.isSelected, pixelRatio: pixelRatio);
      if (icon == null) {
        missing.add(pin.look);
        continue;
      }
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
    await PinIcons.load(looks, pixelRatio);
    if (mounted) setState(() {});
  }
}
