import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/product_status.dart';
import 'package:buy_beacon/widgets/product_label_chip.dart';
import 'package:flutter/material.dart';

class ShopDetails extends StatelessWidget {
  final ShopLocation shop;
  final double distance;
  final VoidCallback onClose;

  const ShopDetails({super.key, required this.shop, required this.distance, required this.onClose});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(shop.name, style: theme.textTheme.headlineSmall),
                  Text(
                    [
                      shortDistance(distance),
                      if (shop.targetProducts.isNotEmpty) 'Ales de tine',
                    ].join(' · '),
                    style: theme.textTheme.bodyMedium!.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            IconButton(icon: const Icon(Icons.close), tooltip: 'Închide', onPressed: onClose),
          ],
        ),
        const SizedBox(height: 12),
        Text('Produse din lista ta', style: theme.textTheme.titleMedium),
        const SizedBox(height: 4),
        for (final label in ProductLabel.values)
          for (final product in shop.products)
            if (ProductLabel.of(shop.availability[product]) == label) ...[
              Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(vertical: 8),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 8,
                  runSpacing: 4,
                  children: [
                    Text(product, style: theme.textTheme.bodyLarge),
                    ProductLabelChip(label),
                  ],
                ),
              ),
              const Divider(),
            ],
      ],
    );
  }
}
