import 'package:buy_beacon/theme/app_colors.dart';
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
    return Material(
      color: isWarning ? AppColors.amberSoft : AppColors.blueSoft,
      borderRadius: BorderRadius.circular(8),
      child: Padding(
        padding: EdgeInsets.fromLTRB(12, 12, 12, actions.isEmpty ? 12 : 0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              spacing: 12,
              children: [
                if (icon != null) Icon(icon),
                Expanded(child: Text(text)),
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
