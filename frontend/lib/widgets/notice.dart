import 'package:flutter/material.dart';

class Notice extends StatelessWidget {
  final String text;
  final IconData? icon;
  final bool isWarning;
  final List<Widget> actions;

  const Notice(this.text, {super.key, this.icon, this.isWarning = false, this.actions = const []});

  @override
  Widget build(BuildContext context) {
    final icon = this.icon;
    final colors = Theme.of(context).colorScheme;
    final foreground = isWarning ? colors.onTertiaryContainer : colors.onPrimaryContainer;
    return Material(
      color: isWarning ? colors.tertiaryContainer : colors.primaryContainer,
      borderRadius: BorderRadius.circular(8),
      child: Padding(
        padding: EdgeInsets.fromLTRB(12, 12, 12, actions.isEmpty ? 12 : 0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              spacing: 12,
              children: [
                if (icon != null) Icon(icon, color: foreground),
                Expanded(
                  child: Text(text, style: TextStyle(color: foreground)),
                ),
              ],
            ),
            if (actions.isNotEmpty)
              OverflowBar(alignment: MainAxisAlignment.end, children: actions),
          ],
        ),
      ),
    );
  }
}
