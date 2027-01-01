import 'package:buy_beacon/theme/app_colors.dart';
import 'package:flutter/material.dart';

class LoadingBar extends StatelessWidget {
  const LoadingBar({super.key});

  @override
  Widget build(BuildContext context) =>
      const LinearProgressIndicator(color: AppColors.ink, backgroundColor: AppColors.lime);
}
