import 'dart:math' as math;

import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/repositories/shop_search_repository.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

class ShopSearchMap extends StatefulWidget {
  final ShopResults results;
  final bool viewport;
  final ValueChanged<LatLngBounds>? onSearch;
  final ValueChanged<StoreChoice> onChoose;

  const ShopSearchMap({
    super.key,
    required this.results,
    required this.viewport,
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
    final points = results.shops.map(_point);
    final lat = points.map((p) => p.latitude);
    final lng = points.map((p) => p.longitude);
    final bounds = LatLngBounds(
      southwest: LatLng(lat.reduce(math.min) - .002, lng.reduce(math.min) - .002),
      northeast: LatLng(lat.reduce(math.max) + .002, lng.reduce(math.max) + .002),
    );
    _map?.moveCamera(CameraUpdate.newLatLngBounds(bounds, 36));
  }

  void _select(ShopLocation shop, {bool fromPin = false}) {
    setState(() => _selected = shop);
    if (!fromPin) _map?.animateCamera(CameraUpdate.newLatLng(_point(shop)));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_list.hasClients || _selected != shop) return;
      final offset = widget.results.shops.indexOf(shop) * 72.0;
      _list.jumpTo(math.min(offset, _list.position.maxScrollExtent));
    });
  }

  @override
  Widget build(BuildContext context) {
    final (:center, :shops) = widget.results;
    final selected = _selected;
    return Column(
      children: [
        Expanded(
          flex: 3,
          child: Stack(
            fit: StackFit.expand,
            children: [
              GoogleMap(
                initialCameraPosition: CameraPosition(target: center, zoom: 11),
                mapToolbarEnabled: false,
                rotateGesturesEnabled: false,
                tiltGesturesEnabled: false,
                onMapCreated: (controller) {
                  _map = controller;
                  _fit();
                },
                markers: {
                  for (final shop in shops)
                    Marker(
                      markerId: MarkerId(shop.shopId!),
                      position: _point(shop),
                      icon: BitmapDescriptor.defaultMarkerWithHue(
                        selected == shop ? BitmapDescriptor.hueAzure : BitmapDescriptor.hueRed,
                      ),
                      consumeTapEvents: true,
                      onTap: () => _select(shop, fromPin: true),
                    ),
                },
              ),
              Align(
                alignment: Alignment.topCenter,
                child: FilledButton.tonalIcon(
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
            ],
          ),
        ),
        if (shops.isNotEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 4),
            child: Text(
              '${shops.length} ${shops.length == 1 ? "magazin" : "magazine"} · ${shops.first.isOpenStreetMap ? "© OpenStreetMap contributors" : "Google Maps"}',
              style: Theme.of(context).textTheme.bodySmall,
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
                  itemExtent: 72,
                  itemBuilder: (_, index) {
                    final shop = shops[index];
                    final km = calculateDistance(center, _point(shop)) / 1000;
                    return ListTile(
                      selected: selected == shop,
                      selectedTileColor: Theme.of(context).colorScheme.secondaryContainer,
                      leading: Icon(selected == shop ? Icons.check_circle : Icons.place_outlined),
                      title: Text(shop.name, maxLines: 1, overflow: TextOverflow.ellipsis),
                      subtitle: Text(
                        '${km.toStringAsFixed(2).replaceAll(".", ",")} km de centrul căutării',
                      ),
                      onTap: () => _select(shop),
                    );
                  },
                ),
        ),
        if (selected != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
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
