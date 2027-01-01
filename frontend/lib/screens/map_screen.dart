import 'dart:core';

import 'package:buy_beacon/models/app_location.dart';
import 'package:buy_beacon/models/product_category.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:buy_beacon/widgets/stop_app_button.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:provider/provider.dart';

import '../utils/closest_shops.dart';
import '../utils/location_utils.dart';
import '../utils/stock_texts.dart';

class MapScreen extends StatefulWidget {
  const MapScreen({super.key});

  @override
  State<MapScreen> createState() => _MapScreenState();
}

class _MapScreenState extends State<MapScreen> {
  // Markers within this radius are shown at all -- shops further away aren't
  // relevant enough to clutter the map with. Kept in sync with the notification
  // geofence radius (GeofenceService.addGeofences) only for the "yellow" tier;
  // this outer radius is purely a display concern.
  static const double _nearRadiusMeters = 500;
  static const double _visibleRadiusMeters = 1000;

  GoogleMapController? _mapController;

  @override
  void dispose() {
    _mapController?.dispose();
    super.dispose();
  }

  void _onMapCreated(GoogleMapController controller) {
    _mapController = controller;
  }

  void _updateCameraPosition(AppLocation? userLocation) {
    if (_mapController == null || userLocation == null) return;

    _mapController?.animateCamera(
      CameraUpdate.newLatLng(LatLng(userLocation.latitude, userLocation.longitude)),
    );
  }

  Set<Marker> _createShopMarkers(
    List<ShopLocation> allLocations,
    Map<String, ProductCategory> productCategories,
    AppLocation? userLocation,
    ShopPreference shopPreference,
  ) {
    final Set<Marker> markers = {};
    if (userLocation == null || allLocations.isEmpty) {
      return markers;
    }

    final userLatLng = LatLng(userLocation.latitude, userLocation.longitude);

    // Distance-based, computed directly rather than relying on native geofence
    // ENTER/EXIT events: those drive notifications (see NotificationDecisionService,
    // unchanged) but are too slow/inconsistent to also drive map rendering -- on a
    // fixed/simulated location they may never fire for most nearby shops at all.
    final shopsWithDistance = allLocations
        .map(
          (shop) => (
            shop: shop,
            distance: calculateDistance(userLatLng, LatLng(shop.latitude, shop.longitude)),
          ),
        )
        .where(
          (entry) =>
              entry.distance <= _visibleRadiusMeters ||
              entry.shop.isChosen ||
              entry.shop.hasKnownStock,
        )
        .toList();

    if (shopsWithDistance.isEmpty) {
      return markers;
    }

    final highlighted = highlightedShops(
      shops: shopsWithDistance.map((entry) => entry.shop),
      productCategories: productCategories,
      userPosition: userLatLng,
      preferStockWithin: shopPreference == ShopPreference.inStock ? _nearRadiusMeters : 0,
    );

    for (final entry in shopsWithDistance) {
      final shop = entry.shop;
      final distance = entry.distance;

      String stockSnippet = stockAtShop(shop, shop.products);
      if (stockSnippet.length > 200) {
        stockSnippet = '${stockSnippet.substring(0, 200)}...';
      }

      final double hue =
          highlighted[shop]?.markerHue ??
          (distance <= _nearRadiusMeters ? BitmapDescriptor.hueYellow : BitmapDescriptor.hueRed);

      markers.add(
        Marker(
          // Chain branches often share the exact same display name. Coordinates
          // keep every physical branch as a separate marker.
          markerId: MarkerId(shop.key),
          position: LatLng(shop.latitude, shop.longitude),
          infoWindow: InfoWindow(
            title: shop.targetProducts.isEmpty ? shop.name : chosenShopTitle(shop.name),
            snippet: '$stockSnippet · ${shortDistance(distance)}',
          ),
          icon: BitmapDescriptor.defaultMarkerWithHue(hue),
        ),
      );
    }
    return markers;
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final shopPreference = context.watch<SettingsService>().shopPreference;
    // The top-level consumer listens for user location changes.
    return Consumer2<LocationService, ShoppingOrchestrator>(
      builder: (context, locationService, orchestrator, child) {
        final userLocation = locationService.userLocation;

        // Show a loading indicator until we have the user's location.
        if (userLocation == null) {
          return Scaffold(
            appBar: AppBar(
              title: const Text('Magazine apropiate'),
              actions: const [StopAppButton()],
            ),
            body: const Center(child: Text('Se caută poziția ta...')),
          );
        }

        _updateCameraPosition(userLocation);

        // Once we have the user's location, we build the map.
        // The StreamBuilder listens for shop location and loading state changes.
        return StreamBuilder<ShoppingState>(
          stream: orchestrator.onStateChanged,
          initialData: orchestrator.currentState, // Use current state for initial build
          builder: (context, snapshot) {
            final allShopLocations = snapshot.data?.shopLocations ?? [];
            final isLoading = snapshot.data?.isLoading ?? false;

            final initialCameraPosition = LatLng(userLocation.latitude, userLocation.longitude);

            final Set<Marker> currentMarkers = _createShopMarkers(
              allShopLocations,
              snapshot.data?.productCategories ?? const {},
              userLocation,
              shopPreference,
            );

            return Scaffold(
              appBar: AppBar(
                title: const Text('Magazine apropiate'),
                actions: const [RefreshStockButton(), StopAppButton()],
                bottom: PreferredSize(
                  preferredSize: const Size.fromHeight(4.0),
                  child: isLoading ? const LinearProgressIndicator() : const SizedBox.shrink(),
                ),
              ),
              body: Stack(
                children: [
                  ShopMap(
                    initialCameraPosition: CameraPosition(
                      target: initialCameraPosition,
                      zoom: 15.0,
                    ),
                    locationAvailable: true,
                    markers: currentMarkers,
                    onMapCreated: _onMapCreated,
                  ),
                  if (allShopLocations.any((shop) => shop.isOpenStreetMap))
                    Positioned(
                      left: 8,
                      bottom: 8,
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          color: theme.colorScheme.surface.withValues(alpha: 0.9),
                          borderRadius: BorderRadius.circular(4),
                        ),
                        child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
                          child: Text(
                            'Date magazine © OpenStreetMap contributors',
                            style: theme.textTheme.labelSmall,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            );
          },
        );
      },
    );
  }
}
