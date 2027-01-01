import 'package:flutter/material.dart';

class MenuAction {
  final String label;
  final VoidCallback onSelected;
  final bool isDangerous;

  const MenuAction(this.label, this.onSelected, {this.isDangerous = false});
}

class TitledMenu extends StatelessWidget {
  final String title;
  final IconData icon;
  final String tooltip;
  final List<MenuAction> actions;

  const TitledMenu({
    super.key,
    required this.title,
    required this.icon,
    required this.tooltip,
    required this.actions,
  });

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return PopupMenuButton<VoidCallback>(
      icon: Icon(icon),
      tooltip: tooltip,
      onSelected: (run) => run(),
      itemBuilder: (_) => [
        PopupMenuItem(
          enabled: false,
          child: Text(
            title,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.titleMedium!.copyWith(color: theme.colorScheme.onSurface),
          ),
        ),
        const PopupMenuDivider(),
        for (final action in actions)
          PopupMenuItem(
            value: action.onSelected,
            child: Text(
              action.label,
              style: action.isDangerous ? TextStyle(color: theme.colorScheme.error) : null,
            ),
          ),
      ],
    );
  }
}
