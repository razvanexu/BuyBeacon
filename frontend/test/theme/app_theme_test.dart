import 'dart:convert';
import 'dart:math';

import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/theme/app_theme.dart';
import 'package:buy_beacon/theme/dark_map_style.dart';
import 'package:buy_beacon/utils/map_pins.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

double contrast(Color first, Color second) {
  final light = [first.computeLuminance(), second.computeLuminance()];
  return (light.reduce(max) + 0.05) / (light.reduce(min) + 0.05);
}

void main() {
  for (final (name, theme) in [('light', AppTheme.light), ('dark', AppTheme.dark)]) {
    final colors = theme.colorScheme;
    final page = theme.scaffoldBackgroundColor;

    group('$name theme:', () {
      test('text can be read on every background', () {
        final pairs = {
          'text on the page': (colors.onSurface, page),
          'text on a card': (colors.onSurface, colors.surface),
          'text on a header': (colors.onSurface, colors.surfaceContainerHighest),
          'hint on the page': (colors.onSurfaceVariant, page),
          'hint on a card': (colors.onSurfaceVariant, colors.surface),
          'hint on a header': (colors.onSurfaceVariant, colors.surfaceContainerHighest),
          'hint on a store header': (colors.onSurfaceVariant, colors.secondaryContainer),
          'error on the page': (colors.error, page),
          'error on a card': (colors.error, colors.surface),
          'danger button': (colors.onError, colors.error),
          'chosen row': (colors.onSecondaryContainer, colors.secondaryContainer),
          'warning': (colors.onTertiaryContainer, colors.tertiaryContainer),
          'information': (colors.onPrimaryContainer, colors.primaryContainer),
          'refusal': (colors.onErrorContainer, colors.errorContainer),
          'top bar': (theme.appBarTheme.foregroundColor!, theme.appBarTheme.backgroundColor!),
          'logo': (AppColors.lime, theme.appBarTheme.backgroundColor!),
          'message': (colors.onInverseSurface, colors.inverseSurface),
          'message action': (colors.inversePrimary, colors.inverseSurface),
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
          for (final background in [field.fillColor!, page]) {
            expect(contrast(border.borderSide.color, background), greaterThanOrEqualTo(3));
          }
        }
      });

      test('the icon of every category can be seen on a card', () {
        for (final style in CategoryStyle.values) {
          final color = style.color.readableOn(theme.brightness);
          expect(contrast(color, colors.surface), greaterThanOrEqualTo(3), reason: style.name);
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
        ]) {
          expect(style!.fontFamily, AppTheme.fontFamily);
          expect(style.fontWeight!.value, greaterThanOrEqualTo(FontWeight.w400.value));
        }
      });
    });
  }

  test('the icon on a pin can be seen', () {
    for (final tone in PinTone.values) {
      expect(contrast(tone.iconColor, tone.color), greaterThanOrEqualTo(3), reason: tone.name);
    }
  });

  test('the dark map style is a valid list of rules with colours', () {
    final rules = jsonDecode(darkMapStyle) as List;
    expect(rules, isNotEmpty);
    for (final rule in rules.cast<Map<String, dynamic>>()) {
      final color = ((rule['stylers'] as List).single as Map)['color'] as String;
      expect(color, matches(RegExp(r'^#[0-9a-f]{6}$')));
    }
  });
}
