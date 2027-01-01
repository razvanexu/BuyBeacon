import 'package:buy_beacon/models/store_choice.dart';
import 'package:flutter/material.dart';

class StoreHeader extends StatelessWidget {
  final StoreChoice store;
  final String? distance;
  final VoidCallback? onAdd;

  const StoreHeader({super.key, required this.store, required this.distance, required this.onAdd});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
      child: Material(
        color: store.isAnywhere
            ? theme.colorScheme.surfaceContainerHighest
            : theme.colorScheme.secondaryContainer,
        borderRadius: BorderRadius.circular(8),
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 48),
          child: Row(
            spacing: 8,
            children: [
              const SizedBox(width: 4),
              Expanded(child: Text(store.label, style: theme.textTheme.titleMedium)),
              if (distance case final distance?)
                Text(
                  distance,
                  style: theme.textTheme.bodyMedium!.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              if (onAdd != null)
                IconButton(
                  icon: const Icon(Icons.add),
                  tooltip: 'Adaugă la ${store.label}',
                  onPressed: onAdd,
                )
              else
                const SizedBox(width: 4),
            ],
          ),
        ),
      ),
    );
  }
}
