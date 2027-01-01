import 'package:buy_beacon/theme/app_colors.dart';
import 'package:flutter/material.dart';

class AppLogo extends StatelessWidget {
  const AppLogo({super.key});

  @override
  Widget build(BuildContext context) {
    return const Row(
      mainAxisSize: MainAxisSize.min,
      spacing: 8,
      children: [
        Image(
          image: AssetImage('assets/logo/logo_mark.png'),
          height: 36,
          excludeFromSemantics: true,
        ),
        Text.rich(
          TextSpan(
            text: 'Buy',
            children: [
              TextSpan(
                text: 'Beacon',
                style: TextStyle(color: AppColors.lime),
              ),
            ],
          ),
          style: TextStyle(color: AppColors.surface, fontWeight: FontWeight.w300),
        ),
      ],
    );
  }
}
