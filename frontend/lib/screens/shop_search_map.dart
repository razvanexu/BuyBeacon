import 'dart:math' as math;

import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/repositories/shop_search_repository.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:buy_beacon/widgets/shop_map.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:provider/provider.dart';

typedef ShopDistance = ({ShopLocation shop, double meters});

List<ShopDistance> shopsByDistance(List<ShopLocation> shops, LatLng origin) {
  return [
    for (final shop in shops)
      (shop: shop, meters: calculateDistance(origin, LatLng(shop.latitude, shop.longitude))),
  ]..sort((a, b) {
    final distance = a.meters.compareTo(b.meters);
    return distance != 0 ? distance : a.shop.shopId!.compareTo(b.shop.shopId!);
  });
}

class ShopSearchMap extends StatefulWidget {
  final ShopResults results;
  final bool viewport;
  final bool nearby;
  final ValueChanged<LatLngBounds>? onSearch;
  final ValueChanged<StoreChoice> onChoose;

  const ShopSearchMap({
    super.key,
    required this.results,
    required this.viewport,
    required this.nearby,
    required this.onSearch,
    required this.onChoose,
  });

  @override
  State<ShopSearchMap> createState() => _ShopSearchMapState();
}

class _ShopSearchMapState extends State<ShopSearchMap> {
  GoogleMapController? _map;
  ShopLocation? _selected;
  final _list = ScrollController();

  static const double _rowHeight = 72;

  @override
  void dispose() {
    _list.dispose();
    super.dispose();
  }

  @override
  void didUpdateWidget(ShopSearchMap oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.results != widget.results) {
      _selected = null;
      if (_list.hasClients) _list.jumpTo(0);
      if (!widget.viewport) _fit();
    }
  }

  LatLng _point(ShopLocation shop) => LatLng(shop.latitude, shop.longitude);

  void _fit() {
    final results = widget.results;
    if (results.shops.isEmpty) {
      _map?.moveCamera(CameraUpdate.newLatLngZoom(results.center, 11));
      return;
    }
    final points = [...results.shops.map(_point), if (widget.nearby) results.center];
    final lat = points.map((p) => p.latitude);
    final lng = points.map((p) => p.longitude);
    final bounds = LatLngBounds(
      southwest: LatLng(lat.reduce(math.min) - .002, lng.reduce(math.min) - .002),
      northeast: LatLng(lat.reduce(math.max) + .002, lng.reduce(math.max) + .002),
    );
    _map?.moveCamera(CameraUpdate.newLatLngBounds(bounds, 36));
  }

  void _select(ShopLocation shop, int index, {bool fromPin = false}) {
    setState(() => _selected = shop);
    if (!fromPin) {
      final user = context.read<LocationService>().userLocation;
      if (widget.nearby && user != null) {
        final point = _point(shop);
        _map?.animateCamera(
          CameraUpdate.newLatLngBounds(
            LatLngBounds(
              southwest: LatLng(
                math.min(user.latitude, point.latitude) - .001,
                math.min(user.longitude, point.longitude) - .001,
              ),
              northeast: LatLng(
                math.max(user.latitude, point.latitude) + .001,
                math.max(user.longitude, point.longitude) + .001,
              ),
            ),
            36,
          ),
        );
      } else {
        _map?.animateCamera(CameraUpdate.newLatLng(_point(shop)));
      }
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_list.hasClients || _selected != shop) return;
      final offset = index * _rowHeight;
      _list.jumpTo(math.min(offset, _list.position.maxScrollExtent));
    });
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final (:center, :shops, :radiusMeters) = widget.results;
    final user = context.watch<LocationService>().userLocation;
    final origin = user == null ? center : LatLng(user.latitude, user.longitude);
    final rows = shopsByDistance(shops, origin);
    final selected = _selected;
    return Column(
      children: [
        Expanded(
          flex: 3,
          child: Stack(
            fit: StackFit.expand,
            children: [
              ShopMap(
                initialCameraPosition: CameraPosition(target: center, zoom: 11),
                picking: true,
                onMapCreated: (controller) {
                  _map = controller;
                  _fit();
                },
                onLocate: user == null
                    ? null
                    : () => _map?.animateCamera(CameraUpdate.newLatLngZoom(origin, 15)),
                pins: [
                  for (final (index, row) in rows.indexed)
                    ShopPin(
                      id: row.shop.shopId!,
                      position: _point(row.shop),
                      look: (
                        category: CategoryStyle.other,
                        tone: selected == row.shop ? PinTone.picked : PinTone.result,
                      ),
                      isSelected: selected == row.shop,
                      onTap: () => _select(row.shop, index, fromPin: true),
                    ),
                ],
              ),
              Positioned(
                left: 12,
                top: 12,
                right: 72,
                child: Align(
                  alignment: Alignment.topLeft,
                  child: OutlinedButton.icon(
                    icon: const Icon(Icons.search),
                    label: const Text('Caută în această zonă'),
                    onPressed: widget.onSearch == null
                        ? null
                        : () async {
                            final bounds = await _map?.getVisibleRegion();
                            if (mounted && bounds != null) widget.onSearch?.call(bounds);
                          },
                  ),
                ),
              ),
            ],
          ),
        ),
        if (shops.isNotEmpty)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  shops.length == 1 ? '1 magazin' : '${shops.length} magazine',
                  style: theme.textTheme.titleSmall,
                ),
                Text(
                  [
                    if (user == null) 'Distanțe din centrul căutării',
                    if (!widget.nearby && !widget.viewport && (radiusMeters ?? 0) > 0)
                      'Raza căutării: ${shortDistance(radiusMeters!.toDouble())}',
                    shops.first.isOpenStreetMap ? '© OpenStreetMap contributors' : 'Google Maps',
                  ].join(' · '),
                  style: theme.textTheme.bodySmall!.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
        Expanded(
          flex: 2,
          child: shops.isEmpty
              ? const SingleChildScrollView(
                  padding: EdgeInsets.all(16),
                  child: Text(
                    'Nu am găsit niciun magazin cu acest nume. Încearcă altă denumire sau schimbă zona de căutare.',
                  ),
                )
              : ListView.builder(
                  controller: _list,
                  itemCount: shops.length,
                  itemExtent: _rowHeight,
                  itemBuilder: (_, index) {
                    final (:shop, :meters) = rows[index];
                    return ChoiceTile(
                      leading: Icon(
                        CategoryStyle.other.icon,
                        color: (selected == shop ? PinTone.picked : PinTone.result).color
                            .readableOn(theme.brightness),
                      ),
                      title: shop.name,
                      titleMaxLines: 1,
                      trailing: Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: Text(shortDistance(meters), style: theme.textTheme.bodyMedium),
                      ),
                      isSelected: selected == shop,
                      onTap: () => _select(shop, index),
                    );
                  },
                ),
        ),
        if (selected != null)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 16),
            child: SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () => widget.onChoose(StoreChoice.shop(selected.shopId!, selected.name)),
                child: Text('Alege ${selected.name}', maxLines: 1, overflow: TextOverflow.ellipsis),
              ),
            ),
          ),
      ],
    );
  }
}
