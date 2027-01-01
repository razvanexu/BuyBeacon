import 'dart:async';

import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

Future<void> confirmAndStopApp(BuildContext context) async {
  final orchestrator = context.read<ShoppingOrchestrator>();
  final navigator = Navigator.of(context, rootNavigator: true);
  final confirmed = await showDialog<bool>(
    context: context,
    builder: (dialogContext) {
      final colors = Theme.of(dialogContext).colorScheme;
      return AlertDialog(
        title: const Text('Oprești BuyBeacon?'),
        content: const Text(
          'Localizarea și notificările se opresc și aplicația se închide. '
          'Pornesc din nou când redeschizi aplicația.',
        ),
        actions: [
          Row(
            spacing: 12,
            children: [
              Expanded(
                child: OutlinedButton(
                  onPressed: () => Navigator.pop(dialogContext, false),
                  child: const Text('Anulează'),
                ),
              ),
              Expanded(
                child: FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: colors.error,
                    foregroundColor: colors.onError,
                  ),
                  onPressed: () => Navigator.pop(dialogContext, true),
                  child: const Text('Oprește'),
                ),
              ),
            ],
          ),
        ],
      );
    },
  );
  if (confirmed != true || !navigator.mounted) return;
  unawaited(
    showDialog<void>(
      context: navigator.context,
      barrierDismissible: false,
      builder: (_) => const _Stopping(),
    ),
  );
  try {
    await orchestrator.shutdown();
  } finally {
    navigator.pop();
  }
  await SystemNavigator.pop();
}

class _Stopping extends StatelessWidget {
  const _Stopping();

  @override
  Widget build(BuildContext context) {
    return const PopScope(
      canPop: false,
      child: AlertDialog(
        content: Row(
          spacing: 16,
          children: [
            SizedBox.square(dimension: 24, child: CircularProgressIndicator(strokeWidth: 3)),
            Expanded(child: Text('Se oprește BuyBeacon...')),
          ],
        ),
      ),
    );
  }
}
