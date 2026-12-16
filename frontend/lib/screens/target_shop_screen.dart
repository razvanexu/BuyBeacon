import 'dart:developer';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/product_count.dart';
import 'package:buy_beacon/utils/store_groups.dart';
import 'package:diacritic/diacritic.dart';
import 'package:flutter/material.dart';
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
  ).keys.where((store) => !store.isAnywhere).toList();

  List<NearbyShop> _shops = [];
  bool _isLoadingShops = true;
  Object? _shopsError;

  List<StoreChain> _chains = [];
  bool _isLoadingChains = true;
  Object? _chainsError;

  String _query = '';

  @override
  void initState() {
    super.initState();
    _loadShops();
    _loadChains();
  }

  Future<void> _loadShops() async {
    setState(() {
      _isLoadingShops = true;
      _shopsError = null;
    });
    try {
      final orchestrator = context.read<ShoppingOrchestrator>();
      final shops = widget.products.length == 1
          ? await orchestrator.findShopsFor(widget.products.single)
          : await orchestrator.knownShops();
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

  Future<void> _loadChains() async {
    setState(() {
      _isLoadingChains = true;
      _chainsError = null;
    });
    try {
      final chains = await context.read<ProductProvider>().getChains();
      if (!mounted) return;
      setState(() {
        _chains = chains;
        _isLoadingChains = false;
      });
    } catch (e, s) {
      log('Could not load the store chains.', name: 'TargetShop', error: e, stackTrace: s);
      if (!mounted) return;
      setState(() {
        _isLoadingChains = false;
        _chainsError = e;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final isLoading = _isLoadingShops || _isLoadingChains;
    final listed = _listedStores.where((store) => _matches(store.label)).toList();
    final shops = [
      for (final (:shop, :distance) in _shops)
        if (_matches(shop.name))
          if (StoreChoice.shop(shop.shopId!, shop.name) case final store
              when !_listedStores.contains(store))
            (store: store, distance: distance),
    ];
    final chains = [
      for (final chain in _chains)
        if (_matches(chain.name))
          if (StoreChoice.chain(chain.id, chain.name) case final store
              when !_listedStores.contains(store))
            store,
    ];
    final nothingMatches =
        _query.isNotEmpty && !isLoading && listed.isEmpty && shops.isEmpty && chains.isEmpty;
    return Scaffold(
      appBar: AppBar(
        title: Text(_title()),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4.0),
          child: isLoading ? const LinearProgressIndicator() : const SizedBox(height: 4.0),
        ),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(16.0),
            child: TextField(
              decoration: const InputDecoration(
                labelText: 'Caută un lanț sau un magazin',
                prefixIcon: Icon(Icons.search),
                border: OutlineInputBorder(),
              ),
              onChanged: (text) => setState(() => _query = _searchKey(text)),
            ),
          ),
          Expanded(
            child: ListView(
              children: [
                if (_query.isEmpty && widget.products.isNotEmpty)
                  _buildOption(
                    const StoreChoice.anywhere(),
                    title: 'Orice magazin',
                    subtitle: 'Te anunțăm lângă cel mai apropiat magazin potrivit',
                  ),
                for (final store in listed) _buildOption(store, subtitle: _listedSubtitle(store)),
                if (nothingMatches)
                  const ListTile(title: Text('Nu am găsit niciun lanț sau magazin cu acest nume.')),
                if (_shopsError case final error?)
                  _buildError(error, _loadShops)
                else if (!_isLoadingShops &&
                    _shops.isEmpty &&
                    _query.isEmpty &&
                    widget.products.length == 1)
                  const ListTile(
                    title: Text('Nu am găsit magazine apropiate pentru acest produs.'),
                  ),
                if (shops.isNotEmpty) ...[
                  _buildHeader('Magazine apropiate'),
                  for (final (:store, :distance) in shops)
                    _buildOption(store, subtitle: _distance(distance)),
                  Padding(
                    padding: const EdgeInsets.all(16.0),
                    child: Text(_sources(), style: const TextStyle(fontSize: 12)),
                  ),
                ],
                if (_chainsError case final error?) _buildError(error, _loadChains),
                if (chains.isNotEmpty) ...[
                  _buildHeader('Lanțuri'),
                  for (final store in chains) _buildOption(store),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }

  String _title() {
    final products = widget.products;
    if (products.isEmpty) return 'Alege magazinul';
    if (products.length == 1) return 'Magazin pentru ${products.single.name}';
    return 'Magazin pentru ${productCount(products.length)}';
  }

  String _listedSubtitle(StoreChoice store) {
    if (!_isCurrent(store)) return 'Din lista ta';
    return store.isChain ? 'Lanțul ales acum' : 'Magazinul ales acum';
  }

  bool _isCurrent(StoreChoice store) =>
      _currentChoices.length == 1 && _currentChoices.single == store;

  Widget _buildHeader(String title) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16.0, 16.0, 16.0, 4.0),
      child: Text(title, style: Theme.of(context).textTheme.titleSmall),
    );
  }

  Widget _buildError(Object error, VoidCallback retry) {
    return ListTile(
      leading: const Icon(Icons.error_outline),
      title: Text(errorMessage(error)),
      trailing: TextButton(onPressed: retry, child: const Text('Reîncearcă')),
    );
  }

  Widget _buildOption(StoreChoice store, {String? title, String? subtitle}) {
    final isCurrent = _isCurrent(store);
    return ListTile(
      leading: Icon(isCurrent ? Icons.radio_button_checked : Icons.radio_button_off),
      title: Text(title ?? store.label),
      subtitle: subtitle == null ? null : Text(subtitle),
      selected: isCurrent,
      onTap: () => Navigator.pop<StoreChoice>(context, isCurrent ? null : store),
    );
  }

  bool _matches(String name) => _searchKey(name).contains(_query);

  String _searchKey(String text) {
    return removeDiacritics(text).toLowerCase().replaceAll(RegExp('[^a-z0-9]'), '');
  }

  String _sources() {
    final sources = [
      if (_shops.any((nearby) => nearby.shop.isOpenStreetMap)) '© OpenStreetMap contributors',
      if (_shops.any((nearby) => !nearby.shop.isOpenStreetMap)) 'Google Maps',
    ];
    return 'Date magazine: ${sources.join(', ')}';
  }

  String _distance(double meters) {
    return 'La ${(meters / 1000).toStringAsFixed(2).replaceAll('.', ',')} km';
  }
}
