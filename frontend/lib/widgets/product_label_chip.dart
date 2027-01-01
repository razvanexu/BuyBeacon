import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/product_status.dart';
import 'package:flutter/material.dart';

class ProductLabelChip extends StatelessWidget {
  final ProductLabel label;

  const ProductLabelChip(this.label, {super.key});

  @override
  Widget build(BuildContext context) {
    final background = switch (label) {
      ProductLabel.inStock => AppColors.limeSoft,
      ProductLabel.oldStock => AppColors.amberSoft,
      ProductLabel.soldHere => AppColors.header,
      ProductLabel.possible => AppColors.blueSoft,
      ProductLabel.notSold => AppColors.redSoft,
    };
    return DecoratedBox(
      decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(6)),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
        child: Text(
          label.text,
          style: Theme.of(context).textTheme.labelMedium!.copyWith(
            color: label == ProductLabel.notSold ? AppColors.red : AppColors.ink,
          ),
        ),
      ),
    );
  }
}
