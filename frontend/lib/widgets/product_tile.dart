import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/product_status.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:buy_beacon/widgets/product_label_chip.dart';
import 'package:buy_beacon/widgets/titled_menu.dart';
import 'package:flutter/material.dart';

class ProductTile extends StatelessWidget {
  final String name;
  final CategoryStyle category;
  final ProductStatus? status;
  final bool needsCategory;
  final bool isSelecting;
  final bool isSelected;
  final List<MenuAction> actions;
  final VoidCallback? onTap;
  final VoidCallback onLongPress;

  const ProductTile({
    super.key,
    required this.name,
    required this.category,
    required this.status,
    required this.needsCategory,
    required this.isSelecting,
    required this.isSelected,
    required this.actions,
    required this.onTap,
    required this.onLongPress,
  });

  @override
  Widget build(BuildContext context) {
    return ChoiceTile(
      title: name,
      leading: isSelecting
          ? IgnorePointer(
              child: Checkbox(
                value: isSelected,
                materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
                visualDensity: VisualDensity.compact,
                onChanged: (_) {},
              ),
            )
          : needsCategory
          ? const Icon(Icons.help_outline)
          : Icon(category.icon, color: category.color.readableOn(Theme.of(context).brightness)),
      subtitle: _subtitle(context),
      trailing: isSelecting
          ? null
          : TitledMenu(
              title: name,
              icon: Icons.more_horiz,
              tooltip: 'Opțiuni pentru $name',
              actions: actions,
            ),
      isSelected: isSelected,
      onTap: onTap,
      onLongPress: onLongPress,
    );
  }

  Widget? _subtitle(BuildContext context) {
    if (needsCategory) {
      return Text(
        'Alege categoria',
        style: Theme.of(
          context,
        ).textTheme.labelLarge!.copyWith(decoration: isSelecting ? null : TextDecoration.underline),
      );
    }
    final status = this.status;
    if (status == null) return null;
    return Padding(
      padding: const EdgeInsets.only(top: 4),
      child: Wrap(
        spacing: 8,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [ProductLabelChip(status.label), if (status.place case final place?) Text(place)],
      ),
    );
  }
}
