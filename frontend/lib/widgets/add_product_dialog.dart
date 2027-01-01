import 'dart:developer';

import 'package:buy_beacon/utils/error_messages.dart';
import 'package:flutter/material.dart';

class AddProductDialog extends StatefulWidget {
  final String store;
  final Future<bool> Function(String name) onAdd;

  const AddProductDialog({super.key, required this.store, required this.onAdd});

  @override
  State<AddProductDialog> createState() => _AddProductDialogState();
}

class _AddProductDialogState extends State<AddProductDialog> {
  final TextEditingController _controller = TextEditingController();
  bool _isAdding = false;
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _add() async {
    if (_isAdding) return;
    setState(() {
      _isAdding = true;
      _error = null;
    });
    String? error;
    try {
      if (await widget.onAdd(_controller.text)) {
        if (mounted) Navigator.pop(context);
        return;
      }
    } catch (e, s) {
      log('Could not add the product.', name: 'AddProductDialog', error: e, stackTrace: s);
      error = errorMessage(e);
    }
    if (!mounted) return;
    setState(() {
      _isAdding = false;
      _error = error;
    });
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.store),
      content: TextField(
        controller: _controller,
        autofocus: true,
        decoration: InputDecoration(labelText: 'Produs nou', errorText: _error, errorMaxLines: 3),
        onSubmitted: (_) => _add(),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Renunță')),
        FilledButton(onPressed: _isAdding ? null : _add, child: const Text('Adaugă')),
      ],
    );
  }
}
