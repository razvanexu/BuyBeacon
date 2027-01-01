import 'dart:developer';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/shop_search_repository.dart';
import 'package:buy_beacon/screens/shop_search_map.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/product_count.dart';
import 'package:buy_beacon/utils/store_groups.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:buy_beacon/widgets/loading_bar.dart';
import 'package:buy_beacon/widgets/screen_title.dart';
import 'package:buy_beacon/widgets/section_title.dart';
import 'package:buy_beacon/widgets/segment_label.dart';
import 'package:diacritic/diacritic.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
import 'package:provider/provider.dart';

class TargetShopScreen extends StatefulWidget {
  final List<Product> products;

  const TargetShopScreen({super.key, this.products = const []});

  @override
  State<TargetShopScreen> createState() => _TargetShopScreenState();
}

class _TargetShopScreenState extends State<TargetShopScreen> {
  late final Set<StoreChoice> _currentChoices = widget.products.map(StoreChoice.of).toSet();
  late final List<StoreChoice> _listedStores = groupByStore(
    context.read<ProductProvider>().products,
  ).keys.where((store) => store.shopId != null).toList();

  List<NearbyShop> _shops = [];
  bool _isLoadingShops = true;
  Object? _shopsError;

  final _name = TextEditingController();
  final _city = TextEditingController();
  bool _inCity = false;
  bool _searching = false;
  int _revision = 0;
  ShopResults? _results;
  String? _message;
  bool _viewport = false;

  @override
  void initState() {
    super.initState();
    _loadShops();
  }

  @override
  void dispose() {
    _name.dispose();
    _city.dispose();
    super.dispose();
  }

  void _reset() {
    _revision++;
    _searching = false;
    _message = null;
    _results = null;
  }

  Future<void> _search([LatLngBounds? bounds]) async {
    if (_searching) return;
    FocusScope.of(context).unfocus();
    if (_searchKey(_name.text).length < 2 ||
        (bounds == null && _inCity && _searchKey(_city.text).length < 2)) {
      setState(() => _message = 'Scrie cel puțin două litere pentru fiecare nume.');
      return;
    }
    if (bounds != null &&
        (bounds.northeast.latitude - bounds.southwest.latitude > .5 ||
            bounds.northeast.longitude - bounds.southwest.longitude > 1 ||
            bounds.northeast.longitude <= bounds.southwest.longitude)) {
      setState(() => _message = 'Apropie harta pentru a căuta într-o zonă mai mică.');
      return;
    }
    final revision = ++_revision;
    setState(() {
      _searching = true;
      _message = null;
    });
    try {
      final result = await context.read<ShopSearchRepository>().search(
        _name.text,
        city: _inCity && bounds == null ? _city.text : null,
        bounds: bounds,
      );
      if (!mounted || revision != _revision) return;
      setState(() {
        _results = result;
        _viewport = bounds != null;
      });
    } catch (e) {
      if (!mounted || revision != _revision) return;
      setState(
        () => _message = switch (e) {
          ApiException(code: 'CITY_AMBIGUOUS') =>
            'Mai multe localități au acest nume. Alege zona pe hartă.',
          ApiException(code: 'CITY_NOT_FOUND') => 'Nu am găsit orașul. Verifică denumirea.',
          ApiException(code: 'SHOP_DETAILS_UNAVAILABLE') =>
            'Căutarea nu este disponibilă acum. Încearcă din nou.',
          _ => errorMessage(e),
        },
      );
    } finally {
      if (mounted && revision == _revision) setState(() => _searching = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final results = _results;
    return Scaffold(
      appBar: AppBar(title: ScreenTitle('Alege magazinul', subtitle: _subtitle())),
      body: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
              child: TextField(
                controller: _name,
                textInputAction: TextInputAction.search,
                maxLength: 80,
                decoration: InputDecoration(
                  labelText: 'Numele magazinului',
                  counterText: '',
                  suffixIcon: IconButton(
                    tooltip: 'Caută magazinul',
                    icon: const Icon(Icons.search),
                    onPressed: _searching ? null : () => _search(),
                  ),
                ),
                onChanged: (_) => setState(_reset),
                onSubmitted: (_) => _search(),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
              child: SizedBox(
                width: double.infinity,
                child: SegmentedButton<bool>(
                  showSelectedIcon: false,
                  segments: const [
                    ButtonSegment(value: false, label: SegmentLabel('În apropiere · 10 km')),
                    ButtonSegment(value: true, label: SegmentLabel('Oraș și împrejurimi')),
                  ],
                  selected: {_inCity},
                  onSelectionChanged: (selected) => setState(() {
                    _inCity = selected.single;
                    _reset();
                  }),
                ),
              ),
            ),
            if (_inCity)
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
                child: TextField(
                  controller: _city,
                  maxLength: 80,
                  textInputAction: TextInputAction.search,
                  decoration: const InputDecoration(labelText: 'Numele orașului', counterText: ''),
                  onChanged: (_) => setState(_reset),
                  onSubmitted: (_) => _search(),
                ),
              ),
            if (_searching || (_isLoadingShops && results == null)) const LoadingBar(),
            if (_message != null) Padding(padding: const EdgeInsets.all(8), child: Text(_message!)),
            Expanded(
              child: results == null
                  ? _suggestions()
                  : ShopSearchMap(
                      results: results,
                      viewport: _viewport,
                      nearby: !_inCity && !_viewport,
                      onSearch: _searching ? null : _search,
                      onChoose: (store) =>
                          Navigator.pop<StoreChoice>(context, _isCurrent(store) ? null : store),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _suggestions() {
    final query = _searchKey(_name.text);
    final listed = _listedStores.where((s) => _searchKey(s.label).contains(query));
    final others = listed.where((store) => !_isCurrent(store)).toList();
    final shops = [
      for (final (:shop, :distance) in _shops)
        if (_searchKey(shop.name).contains(query))
          if (StoreChoice.shop(shop.shopId!, shop.name) case final store
              when !_listedStores.contains(store))
            (store: store, distance: distance),
    ];
    return ListView(
      children: [
        if (query.isNotEmpty) _buildSearchButton(),
        if (query.isEmpty && widget.products.isNotEmpty)
          _buildOption(
            const StoreChoice.anywhere(),
            subtitle: 'Te anunțăm lângă cel mai apropiat magazin potrivit',
          ),
        if (!_inCity) ...[
          for (final store in listed.where(_isCurrent))
            _buildOption(store, subtitle: 'Magazinul ales acum'),
          if (others.isNotEmpty) ...[
            const SectionTitle('Din lista ta'),
            for (final store in others) _buildOption(store),
          ],
          if (_shopsError case final error?)
            _buildError(error, _loadShops)
          else if (!_isLoadingShops &&
              _shops.isEmpty &&
              query.isEmpty &&
              widget.products.length == 1)
            const ListTile(title: Text('Caută un magazin după nume pentru a-l vedea pe hartă.')),
          if (shops.isNotEmpty) ...[
            const SectionTitle('Magazine apropiate'),
            for (final (:store, :distance) in shops) _buildOption(store, distance: distance),
            Padding(
              padding: const EdgeInsets.all(16),
              child: Text(_sources(), style: Theme.of(context).textTheme.bodySmall),
            ),
          ],
        ],
      ],
    );
  }

  Widget _buildSearchButton() {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 4,
        children: [
          FilledButton(
            onPressed: _searching ? null : () => _search(),
            child: Text(
              'Caută „${_name.text.trim()}” pe hartă',
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
          ),
          Text(
            _inCity
                ? 'Din centru până la cel mai îndepărtat punct al graniței'
                : '10 km în jurul tău',
            textAlign: TextAlign.center,
            style: theme.textTheme.bodySmall!.copyWith(color: theme.colorScheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }

  Future<void> _loadShops() async {
    setState(() {
      _isLoadingShops = true;
      _shopsError = null;
    });
    try {
      final orchestrator = context.read<ShoppingOrchestrator>();
      final shops = await orchestrator.knownShops();
      if (!mounted) return;
      setState(() {
        _shops = shops.where((nearby) => nearby.shop.shopId != null).toList();
        _isLoadingShops = false;
      });
    } catch (e, s) {
      log('Could not find shops to choose from.', name: 'TargetShop', error: e, stackTrace: s);
      if (!mounted) return;
      setState(() {
        _isLoadingShops = false;
        _shopsError = e;
      });
    }
  }

  String? _subtitle() {
    final products = widget.products;
    if (products.isEmpty) return null;
    return products.length == 1 ? products.single.name : productCount(products.length);
  }

  bool _isCurrent(StoreChoice store) =>
      _currentChoices.length == 1 && _currentChoices.single == store;

  Widget _buildError(Object error, VoidCallback retry) {
    return ListTile(
      leading: const Icon(Icons.error_outline),
      title: Text(errorMessage(error)),
      trailing: TextButton(onPressed: retry, child: const Text('Reîncearcă')),
    );
  }

  Widget _buildOption(StoreChoice store, {String? subtitle, double? distance}) {
    final isCurrent = _isCurrent(store);
    return ChoiceTile(
      leading: Icon(isCurrent ? Icons.radio_button_checked : Icons.radio_button_off),
      title: store.label,
      subtitle: subtitle == null ? null : Text(subtitle),
      trailing: distance == null
          ? null
          : Padding(
              padding: const EdgeInsets.only(right: 8),
              child: Text(shortDistance(distance), style: Theme.of(context).textTheme.bodyMedium),
            ),
      isSelected: isCurrent,
      onTap: () => Navigator.pop<StoreChoice>(context, isCurrent ? null : store),
    );
  }

  String _searchKey(String text) {
    return removeDiacritics(text).toLowerCase().replaceAll(RegExp('[^a-z0-9]'), '');
  }

  String _sources() {
    final sources = [
      if (_shops.any((nearby) => nearby.shop.isOpenStreetMap)) '© OpenStreetMap contributors',
      if (_shops.any((nearby) => !nearby.shop.isOpenStreetMap && !nearby.shop.isCompany))
        'Google Maps',
      if (_shops.any((nearby) => nearby.shop.isCompany)) 'firme',
    ];
    return 'Date magazine: ${sources.join(', ')}';
  }
}
