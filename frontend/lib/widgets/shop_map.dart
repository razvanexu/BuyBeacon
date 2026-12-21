import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

class ShopMap extends StatelessWidget {
  final CameraPosition initialCameraPosition;
  final Set<Marker> markers;
  final MapCreatedCallback onMapCreated;
  final bool locationAvailable;
  final bool picking;

  const ShopMap({
    super.key,
    required this.initialCameraPosition,
    required this.markers,
    required this.onMapCreated,
    required this.locationAvailable,
    this.picking = false,
  });

  @override
  Widget build(BuildContext context) => GoogleMap(
    initialCameraPosition: initialCameraPosition,
    markers: markers,
    onMapCreated: onMapCreated,
    myLocationEnabled: locationAvailable,
    myLocationButtonEnabled: locationAvailable,
    mapToolbarEnabled: !picking,
    rotateGesturesEnabled: !picking,
    tiltGesturesEnabled: !picking,
  );
}
