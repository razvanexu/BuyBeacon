import 'dart:developer';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:diacritic/diacritic.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

typedef TargetShopChoice = ({String? shopId, String? chainId});

class TargetShopScreen extends StatefulWidget {
  final Product product;

  const TargetShopScreen({super.key, required this.product});

  @override
  State<TargetShopScreen> createState() => _TargetShopScreenState();
}

class _TargetShopScreenState extends State<TargetShopScreen> {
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
      final shops = await context.read<ShoppingOrchestrator>().findShopsFor(widget.product);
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
    final shops = _shops.where((nearby) => _matches(nearby.shop.name)).toList();
    final chains = _chains.where((chain) => _matches(chain.name)).toList();
    final nothingMatches = _query.isNotEmpty && !isLoading && shops.isEmpty && chains.isEmpty;
    return Scaffold(
      appBar: AppBar(
        title: Text('Magazin pentru ${widget.product.name}'),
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
                if (_query.isEmpty) ..._buildCurrentChoice(),
                if (nothingMatches)
                  const ListTile(title: Text('Nu am găsit niciun lanț sau magazin cu acest nume.')),
                if (_shopsError case final error?)
                  _buildError(error, _loadShops)
                else if (!_isLoadingShops && _shops.isEmpty && _query.isEmpty)
                  const ListTile(title: Text('Nu am găsit magazine apropiate pentru acest produs.')),
                if (shops.isNotEmpty) ...[
                  _buildHeader('Magazine apropiate'),
                  for (final nearby in shops)
                    _buildOption(
                      title: nearby.shop.name,
                      subtitle: _distance(nearby.distance),
                      shopId: nearby.shop.shopId,
                    ),
                  Padding(
                    padding: const EdgeInsets.all(16.0),
                    child: Text(_sources(), style: const TextStyle(fontSize: 12)),
                  ),
                ],
                if (_chainsError case final error?) _buildError(error, _loadChains),
                if (chains.isNotEmpty) ...[
                  _buildHeader('Lanțuri'),
                  for (final chain in chains)
                    _buildOption(title: 'Orice ${chain.name}', chainId: chain.id),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }

  List<Widget> _buildCurrentChoice() {
    final shop = widget.product.targetShop;
    final chain = widget.product.targetChain;
    final shopIsListed = _shops.any((nearby) => nearby.shop.shopId == shop?.shopId);
    return [
      _buildOption(
        title: 'Orice magazin',
        subtitle: 'Te anunțăm lângă cel mai apropiat magazin potrivit',
      ),
      if (shop != null && !shopIsListed)
        _buildOption(title: shop.name, subtitle: 'Magazinul ales acum', shopId: shop.shopId),
      if (chain != null)
        _buildOption(
          title: 'Orice ${chain.name}',
          subtitle: 'Lanțul ales acum',
          chainId: chain.id,
        ),
    ];
  }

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

  Widget _buildOption({
    required String title,
    String? subtitle,
    String? shopId,
    String? chainId,
  }) {
    final product = widget.product;
    final isSelected =
        product.targetShop?.shopId == shopId && product.targetChain?.id == chainId;
    return ListTile(
      leading: Icon(isSelected ? Icons.radio_button_checked : Icons.radio_button_off),
      title: Text(title),
      subtitle: subtitle == null ? null : Text(subtitle),
      selected: isSelected,
      onTap: () => Navigator.pop<TargetShopChoice>(
        context,
        isSelected ? null : (shopId: shopId, chainId: chainId),
      ),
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
