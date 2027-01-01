import 'package:buy_beacon/utils/product_status.dart';
import 'package:flutter/material.dart';

class ProductLabelChip extends StatelessWidget {
  final ProductLabel label;

  const ProductLabelChip(this.label, {super.key});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final (background, foreground) = switch (label) {
      ProductLabel.inStock => (colors.secondaryContainer, colors.onSecondaryContainer),
      ProductLabel.oldStock => (colors.tertiaryContainer, colors.onTertiaryContainer),
      ProductLabel.soldHere => (colors.surfaceContainerHighest, colors.onSurface),
      ProductLabel.possible => (colors.primaryContainer, colors.onPrimaryContainer),
      ProductLabel.notSold => (colors.errorContainer, colors.onErrorContainer),
    };
    return DecoratedBox(
      decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(6)),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
        child: Text(label.text, style: theme.textTheme.labelMedium!.copyWith(color: foreground)),
      ),
    );
  }
}
