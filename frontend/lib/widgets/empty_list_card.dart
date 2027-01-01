import 'package:flutter/material.dart';

class EmptyListCard extends StatelessWidget {
  final VoidCallback onAdd;

  const EmptyListCard({super.key, required this.onAdd});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 32, 16, 16),
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            spacing: 12,
            children: [
              Text(
                'Lista ta e goală',
                style: theme.textTheme.headlineSmall,
                textAlign: TextAlign.center,
              ),
              Text(
                'Adaugă un produs ca să primești o notificare când ești lângă un magazin potrivit.',
                style: theme.textTheme.bodyMedium!.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 4),
              FilledButton(onPressed: onAdd, child: const Text('Adaugă primul produs')),
            ],
          ),
        ),
      ),
    );
  }
}
