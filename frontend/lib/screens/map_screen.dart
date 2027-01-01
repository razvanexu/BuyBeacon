import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/widgets/loading_bar.dart';
import 'package:buy_beacon/widgets/map_legend.dart';
import 'package:buy_beacon/widgets/map_panel.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:buy_beacon/widgets/screen_title.dart';
import 'package:buy_beacon/widgets/shop_details.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:provider/provider.dart';

class MapScreen extends StatefulWidget {
  const MapScreen({super.key});

  @override
  State<MapScreen> createState() => _MapScreenState();
}

class _MapScreenState extends State<MapScreen> {
  static const double _zoom = 15;
  static const _title = ScreenTitle('Magazine apropiate', subtitle: 'Pentru lista ta');

  late final LocationService _locationService = context.read<LocationService>();
  GoogleMapController? _map;
  LatLng? _center;
  bool _isMapMoved = false;
  bool _isFollowPaused = false;
  String? _selectedKey;

  @override
  void initState() {
    super.initState();
    _locationService.addListener(_followUser);
  }

  @override
  void dispose() {
    _locationService.removeListener(_followUser);
    _map?.dispose();
    super.dispose();
  }

  LatLng? get _userPosition {
    final location = _locationService.userLocation;
    return location == null ? null : LatLng(location.latitude, location.longitude);
  }

  void _followUser() {
    final position = _userPosition;
    if (_isMapMoved || _isFollowPaused) return;
    if (_map == null || position == null || position == _center) return;
    _center = position;
    _map!.animateCamera(CameraUpdate.newLatLng(position));
  }

  void _returnToUser() {
    final position = _userPosition;
    if (position == null) return;
    _isMapMoved = false;
    _isFollowPaused = false;
    _center = position;
    _map?.animateCamera(CameraUpdate.newLatLngZoom(position, _zoom));
  }

  void _select(ShopLocation shop) {
    _isFollowPaused = true;
    setState(() => _selectedKey = shop.key);
  }

  void _closeDetails() {
    if (_selectedKey == null) return;
    _isFollowPaused = false;
    _center = null;
    setState(() => _selectedKey = null);
  }

  @override
  Widget build(BuildContext context) {
    context.watch<LocationService>();
    final shopPreference = context.watch<SettingsService>().shopPreference;
    final orchestrator = context.read<ShoppingOrchestrator>();
    final userPosition = _userPosition;
    if (userPosition == null) {
      return Scaffold(
        appBar: AppBar(title: _title),
        body: const Center(child: Text('Se caută poziția ta...')),
      );
    }

    return StreamBuilder<ShoppingState>(
      stream: orchestrator.onStateChanged,
      initialData: orchestrator.currentState,
      builder: (context, snapshot) {
        final state = snapshot.data ?? ShoppingState();
        final shops = shopsOnMap(
          shops: state.shopLocations,
          productCategories: state.productCategories,
          userPosition: userPosition,
          shopPreference: shopPreference,
          selectedKey: _selectedKey,
        );
        final selected = shops.where((entry) => entry.shop.key == _selectedKey).firstOrNull;
        return Scaffold(
          appBar: AppBar(
            title: _title,
            actions: const [RefreshStockButton()],
            bottom: PreferredSize(
              preferredSize: const Size.fromHeight(4.0),
              child: state.isLoading ? const LoadingBar() : const SizedBox.shrink(),
            ),
          ),
          body: Column(
            children: [
              Expanded(
                child: ShopMap(
                  initialCameraPosition: CameraPosition(target: userPosition, zoom: _zoom),
                  pins: [
                    for (final (:shop, :look, distance: _) in shops)
                      ShopPin(
                        id: shop.key,
                        position: LatLng(shop.latitude, shop.longitude),
                        look: look,
                        isSelected: shop.key == _selectedKey,
                        onTap: () => _select(shop),
                      ),
                  ],
                  onMapCreated: (map) => _map = map,
                  onLocate: _returnToUser,
                  onMoved: () => _isMapMoved = true,
                  onTap: _closeDetails,
                ),
              ),
              MapPanel(
                key: ValueKey(_selectedKey),
                showsOpenStreetMap: state.shopLocations.any((shop) => shop.isOpenStreetMap),
                child: selected == null
                    ? const MapLegend()
                    : ShopDetails(
                        shop: selected.shop,
                        distance: selected.distance,
                        onClose: _closeDetails,
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}
