import 'dart:math';

import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/theme/app_theme.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

double contrast(Color first, Color second) {
  final light = [first.computeLuminance(), second.computeLuminance()];
  return (light.reduce(max) + 0.05) / (light.reduce(min) + 0.05);
}

void main() {
  final theme = AppTheme.light;
  final colors = theme.colorScheme;

  test('text can be read on every background', () {
    final pairs = {
      'text on the page': (colors.onSurface, theme.scaffoldBackgroundColor),
      'hint on the page': (colors.onSurfaceVariant, theme.scaffoldBackgroundColor),
      'hint on a header': (colors.onSurfaceVariant, colors.surfaceContainerHighest),
      'error on the page': (colors.error, theme.scaffoldBackgroundColor),
      'error on its background': (colors.onErrorContainer, colors.errorContainer),
      'hint on a chosen row': (colors.onSurfaceVariant, colors.secondaryContainer),
      'warning': (colors.onTertiaryContainer, theme.bannerTheme.backgroundColor!),
      'top bar': (theme.appBarTheme.foregroundColor!, theme.appBarTheme.backgroundColor!),
      'logo': (AppColors.lime, theme.appBarTheme.backgroundColor!),
      'message action': (
        theme.snackBarTheme.actionTextColor!,
        theme.snackBarTheme.backgroundColor!,
      ),
    };
    for (final MapEntry(key: name, value: (text, background)) in pairs.entries) {
      expect(contrast(text, background), greaterThanOrEqualTo(4.5), reason: name);
    }
  });

  test('button labels can be read, also while the button is disabled', () {
    for (final style in [theme.filledButtonTheme.style!, theme.elevatedButtonTheme.style!]) {
      for (final states in [
        <WidgetState>{},
        {WidgetState.disabled},
      ]) {
        final text = style.foregroundColor!.resolve(states)!;
        final background = style.backgroundColor!.resolve(states)!;
        expect(contrast(text, background), greaterThanOrEqualTo(4.5), reason: '$states');
      }
    }
  });

  test('the border of a field can be seen', () {
    final field = theme.inputDecorationTheme;
    for (final border in [
      field.enabledBorder!,
      field.focusedBorder!,
      field.errorBorder!,
      field.focusedErrorBorder!,
    ]) {
      expect(contrast(border.borderSide.color, field.fillColor!), greaterThanOrEqualTo(3));
      expect(
        contrast(border.borderSide.color, theme.scaffoldBackgroundColor),
        greaterThanOrEqualTo(3),
      );
    }
  });

  test('every text uses the app font and no text is thinner than regular', () {
    final text = theme.textTheme;
    for (final style in [
      text.headlineSmall,
      text.titleLarge,
      text.titleMedium,
      text.titleSmall,
      text.bodyLarge,
      text.bodyMedium,
      text.bodySmall,
      text.labelLarge,
      text.labelMedium,
      text.labelSmall,
      theme.appBarTheme.titleTextStyle,
      theme.listTileTheme.titleTextStyle,
      theme.listTileTheme.subtitleTextStyle,
      theme.dialogTheme.titleTextStyle,
      theme.dialogTheme.contentTextStyle,
      theme.snackBarTheme.contentTextStyle,
      theme.bannerTheme.contentTextStyle,
    ]) {
      expect(style!.fontFamily, AppTheme.fontFamily);
      expect(style.fontWeight!.value, greaterThanOrEqualTo(FontWeight.w400.value));
    }
  });
}
