import 'package:flutter/material.dart';

class ChoiceTile extends StatelessWidget {
  final String title;
  final Widget? leading;
  final Widget? subtitle;
  final Widget? trailing;
  final bool isSelected;
  final VoidCallback? onTap;
  final VoidCallback? onLongPress;

  const ChoiceTile({
    super.key,
    required this.title,
    this.leading,
    this.subtitle,
    this.trailing,
    this.isSelected = false,
    this.onTap,
    this.onLongPress,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
      child: Card(
        clipBehavior: Clip.antiAlias,
        child: ListTile(
          contentPadding: const EdgeInsets.only(left: 12, right: 4),
          horizontalTitleGap: 12,
          minLeadingWidth: 24,
          leading: leading,
          title: Text(title),
          subtitle: subtitle,
          trailing: trailing,
          selected: isSelected,
          onTap: onTap,
          onLongPress: onLongPress,
        ),
      ),
    );
  }
}
