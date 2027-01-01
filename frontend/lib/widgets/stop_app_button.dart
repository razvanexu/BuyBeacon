import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

Future<void> confirmAndStopApp(BuildContext context) async {
  final orchestrator = context.read<ShoppingOrchestrator>();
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
  if (confirmed != true) return;
  await orchestrator.shutdown();
  await SystemNavigator.pop();
}

class StopAppButton extends StatelessWidget {
  const StopAppButton({super.key});

  @override
  Widget build(BuildContext context) {
    return IconButton(
      icon: const Icon(Icons.power_settings_new),
      tooltip: 'Oprește BuyBeacon',
      onPressed: () => confirmAndStopApp(context),
    );
  }
}
