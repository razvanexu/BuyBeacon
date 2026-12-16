import 'dart:developer';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

typedef TargetShopChoice = ({String? shopId});

class TargetShopScreen extends StatefulWidget {
  final Product product;

  const TargetShopScreen({super.key, required this.product});

  @override
  State<TargetShopScreen> createState() => _TargetShopScreenState();
}

class _TargetShopScreenState extends State<TargetShopScreen> {
  List<NearbyShop> _shops = [];
  bool _isLoading = true;
  Object? _error;

  TargetShop? get _target => widget.product.targetShop;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _isLoading = true;
      _error = null;
    });
    try {
      final shops = await context.read<ShoppingOrchestrator>().findShopsFor(widget.product);
      if (!mounted) return;
      setState(() {
        _shops = shops.where((nearby) => nearby.shop.shopId != null).toList();
        _isLoading = false;
      });
    } catch (e, s) {
      log('Could not find shops to choose from.', name: 'TargetShop', error: e, stackTrace: s);
      if (!mounted) return;
      setState(() {
        _isLoading = false;
        _error = e;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final target = _target;
    final error = _error;
    final targetIsListed = _shops.any((nearby) => nearby.shop.shopId == target?.shopId);
    return Scaffold(
      appBar: AppBar(
        title: Text('Magazin pentru ${widget.product.name}'),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4.0),
          child: _isLoading ? const LinearProgressIndicator() : const SizedBox(height: 4.0),
        ),
      ),
      body: ListView(
        children: [
          _buildOption(
            title: 'Orice magazin',
            subtitle: 'Te anunțăm lângă cel mai apropiat magazin potrivit',
            shopId: null,
          ),
          if (target != null && !targetIsListed)
            _buildOption(
              title: target.name,
              subtitle: 'Magazinul ales acum',
              shopId: target.shopId,
            ),
          const Divider(),
          if (error != null)
            ListTile(
              leading: const Icon(Icons.error_outline),
              title: Text(errorMessage(error)),
              trailing: TextButton(onPressed: _load, child: const Text('Reîncearcă')),
            )
          else if (!_isLoading && _shops.isEmpty)
            const ListTile(
              title: Text('Nu am găsit magazine pe care să le poți alege.'),
            ),
          for (final nearby in _shops)
            _buildOption(
              title: nearby.shop.name,
              subtitle: _distance(nearby.distance),
              shopId: nearby.shop.shopId,
            ),
          if (_shops.isNotEmpty)
            Padding(
              padding: const EdgeInsets.all(16.0),
              child: Text(_sources(), style: const TextStyle(fontSize: 12)),
            ),
        ],
      ),
    );
  }

  Widget _buildOption({
    required String title,
    required String subtitle,
    required String? shopId,
  }) {
    final isSelected = _target?.shopId == shopId;
    return ListTile(
      leading: Icon(isSelected ? Icons.radio_button_checked : Icons.radio_button_off),
      title: Text(title),
      subtitle: Text(subtitle),
      selected: isSelected,
      onTap: () => Navigator.pop<TargetShopChoice>(
        context,
        isSelected ? null : (shopId: shopId),
      ),
    );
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
