import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:buy_beacon/widgets/loading_bar.dart';
import 'package:buy_beacon/widgets/screen_title.dart';
import 'package:buy_beacon/widgets/section_title.dart';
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

  final TextEditingController _searchController = TextEditingController();
  late String _searchedText = _query;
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

  String get _query {
    final typed = _searchController.text.trim();
    return typed.isEmpty ? widget.productName.trim() : typed;
  }

  void _onTextChanged(String _) {
    _typingTimer?.cancel();
    if (_query == _searchedText) return;
    _typingTimer = Timer(_typingPause, _load);
  }

  Future<void> _load() async {
    _typingTimer?.cancel();
    final provider = context.read<ProductProvider>();
    final number = ++_searchNumber;
    final text = _query;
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
        title: ScreenTitle('Alege categoria', subtitle: widget.productName),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4.0),
          child: _isLoading ? const LoadingBar() : const SizedBox(height: 4.0),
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
          const SectionTitle('Sugestii'),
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
          const SectionTitle('Categorii principale'),
          ..._mainCategories.map(_buildOption),
        ],
      ],
    );
  }

  Widget _buildOption(CategoryOption option) {
    final parentName = option.parentName;
    final style = CategoryStyle.fromCategoryId(option.id);
    return ChoiceTile(
      leading: Icon(style.icon, color: style.color.readableOn(Theme.of(context).brightness)),
      title: option.name,
      subtitle: parentName == null ? null : Text('în $parentName'),
      isSelected: option.id == widget.selectedCategoryId,
      onTap: () => Navigator.pop(context, option),
    );
  }
}
