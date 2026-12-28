import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class CategoryPickerScreen extends StatefulWidget {
  final String productName;
  final String? selectedCategoryId;

  const CategoryPickerScreen({super.key, required this.productName, this.selectedCategoryId});

  @override
  State<CategoryPickerScreen> createState() => _CategoryPickerScreenState();
}

class _CategoryPickerScreenState extends State<CategoryPickerScreen> {
  static const Duration _typingPause = Duration(milliseconds: 400);

  late final TextEditingController _searchController = TextEditingController(
    text: widget.productName.trim(),
  );
  late String _searchedText = _searchController.text;
  Timer? _typingTimer;
  int _searchNumber = 0;
  List<CategoryOption> _suggestions = [];
  List<CategoryOption> _mainCategories = [];
  bool _isLoading = true;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _typingTimer?.cancel();
    _searchController.dispose();
    super.dispose();
  }

  void _onTextChanged(String text) {
    _typingTimer?.cancel();
    if (text.trim() == _searchedText) return;
    _typingTimer = Timer(_typingPause, _load);
  }

  Future<void> _load() async {
    _typingTimer?.cancel();
    final provider = context.read<ProductProvider>();
    final number = ++_searchNumber;
    final text = _searchController.text.trim();
    setState(() {
      _searchedText = text;
      _isLoading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        text.isEmpty ? Future.value(<CategoryOption>[]) : provider.searchCategories(text),
        _mainCategories.isEmpty ? provider.getMainCategories() : Future.value(_mainCategories),
      ]);
      if (!mounted || number != _searchNumber) return;
      setState(() {
        _suggestions = results[0];
        _mainCategories = results[1];
        _isLoading = false;
      });
    } catch (e, s) {
      log('Could not load the categories.', name: 'CategoryPicker', error: e, stackTrace: s);
      if (!mounted || number != _searchNumber) return;
      setState(() {
        _suggestions = [];
        _isLoading = false;
        _error = e;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Alege categoria'),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4.0),
          child: _isLoading ? const LinearProgressIndicator() : const SizedBox(height: 4.0),
        ),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(16.0),
            child: TextField(
              controller: _searchController,
              decoration: const InputDecoration(
                labelText: 'Caută o categorie',
                prefixIcon: Icon(Icons.search),
                border: OutlineInputBorder(),
              ),
              textInputAction: TextInputAction.search,
              onChanged: _onTextChanged,
              onSubmitted: (_) => _load(),
            ),
          ),
          Expanded(child: _buildResults()),
        ],
      ),
    );
  }

  Widget _buildResults() {
    final error = _error;
    return ListView(
      children: [
        if (error != null)
          ListTile(
            leading: const Icon(Icons.error_outline),
            title: Text(errorMessage(error)),
            trailing: TextButton(onPressed: _load, child: const Text('Reîncearcă')),
          ),
        if (_suggestions.isNotEmpty) ...[
          _buildHeader('Sugestii'),
          ..._suggestions.map(_buildOption),
        ] else if (!_isLoading && error == null && _searchedText.isNotEmpty)
          ListTile(
            title: Text('Nicio sugestie pentru „$_searchedText”.'),
            subtitle: const Text(
              'BuyBeacon caută produse din magazine, nu servicii. '
              'Scrie alt cuvânt sau alege o categorie principală.',
            ),
          ),
        if (_mainCategories.isNotEmpty) ...[
          _buildHeader('Categorii principale'),
          ..._mainCategories.map(_buildOption),
        ],
      ],
    );
  }

  Widget _buildHeader(String text) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16.0, 16.0, 16.0, 4.0),
      child: Text(text, style: Theme.of(context).textTheme.titleSmall),
    );
  }

  Widget _buildOption(CategoryOption option) {
    final parentName = option.parentName;
    return ListTile(
      title: Text(option.name),
      subtitle: parentName == null ? null : Text('în $parentName'),
      selected: option.id == widget.selectedCategoryId,
      onTap: () => Navigator.pop(context, option),
    );
  }
}
