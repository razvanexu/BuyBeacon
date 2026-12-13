import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class GuestListPrompt extends StatefulWidget {
  const GuestListPrompt({super.key});

  @override
  State<GuestListPrompt> createState() => _GuestListPromptState();
}

class _GuestListPromptState extends State<GuestListPrompt> {
  bool _isAsking = false;

  @override
  Widget build(BuildContext context) {
    final count = context.watch<ProductProvider>().movableGuestProducts;
    final isVisible = ModalRoute.isCurrentOf(context) ?? false;
    if (count > 0 && isVisible && !_isAsking) {
      _isAsking = true;
      WidgetsBinding.instance.addPostFrameCallback((_) => _ask());
    }
    return const SizedBox.shrink();
  }

  Future<void> _ask() async {
    if (!mounted) return;
    final provider = context.read<ProductProvider>();
    final count = provider.movableGuestProducts;
    if (count == 0 || ModalRoute.of(context)?.isCurrent != true) {
      setState(() => _isAsking = false);
      return;
    }
    final accepted = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Produse pe telefon'),
        content: Text(_question(count)),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Nu'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Da'),
          ),
        ],
      ),
    );
    if (accepted == true) {
      await _move(provider);
    } else {
      provider.keepGuestProductsOnPhone();
    }
    if (mounted) setState(() => _isAsking = false);
  }

  Future<void> _move(ProductProvider provider) async {
    if (mounted) showMessage(context, 'Se mută produsele în cont...');
    String message;
    try {
      final refusals = await provider.moveGuestProducts();
      message = refusals.isEmpty
          ? 'Produsele au fost mutate în cont.'
          : '${errorMessage(refusals.first)} Rămase pe telefon: ${refusals.length}.';
    } catch (e) {
      message = 'Nu toate produsele au fost mutate. ${errorMessage(e)}';
    }
    if (mounted) showMessage(context, message);
  }

  String _question(int count) {
    if (count == 1) return 'Muți în cont produsul de pe telefon?';
    final lastDigits = count % 100;
    final needsDe = lastDigits == 0 || lastDigits > 19;
    return 'Muți în cont cele $count ${needsDe ? 'de ' : ''}produse de pe telefon?';
  }
}
