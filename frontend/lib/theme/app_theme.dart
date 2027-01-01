import 'package:buy_beacon/theme/app_colors.dart';
import 'package:flutter/material.dart';

abstract final class AppTheme {
  static const fontFamily = 'Manrope';

  static const _radius = BorderRadius.all(Radius.circular(8));
  static const _cardRadius = BorderRadius.all(Radius.circular(12));
  static const _buttonShape = RoundedRectangleBorder(borderRadius: _radius);
  static const _buttonSize = Size(48, 48);
  static const _buttonPadding = EdgeInsets.symmetric(horizontal: 16);

  static const _colors = ColorScheme(
    brightness: Brightness.light,
    primary: AppColors.ink,
    onPrimary: AppColors.surface,
    primaryContainer: AppColors.limeSoft,
    onPrimaryContainer: AppColors.ink,
    secondary: AppColors.ink,
    onSecondary: AppColors.surface,
    secondaryContainer: AppColors.limeSoft,
    onSecondaryContainer: AppColors.ink,
    tertiary: AppColors.lime,
    onTertiary: AppColors.ink,
    tertiaryContainer: AppColors.amberSoft,
    onTertiaryContainer: AppColors.ink,
    error: AppColors.red,
    onError: AppColors.surface,
    errorContainer: AppColors.redSoft,
    onErrorContainer: AppColors.red,
    surface: AppColors.surface,
    onSurface: AppColors.ink,
    onSurfaceVariant: AppColors.muted,
    surfaceContainerLowest: AppColors.surface,
    surfaceContainerLow: AppColors.surface,
    surfaceContainer: AppColors.surface,
    surfaceContainerHigh: AppColors.surface,
    surfaceContainerHighest: AppColors.header,
    outline: AppColors.border,
    outlineVariant: AppColors.line,
    inverseSurface: AppColors.ink,
    onInverseSurface: AppColors.surface,
    inversePrimary: AppColors.lime,
    surfaceTint: Colors.transparent,
  );

  static final _text = TextTheme(
    headlineSmall: _style(24, FontWeight.w700, height: 1.3),
    titleLarge: _style(20, FontWeight.w700, height: 1.3),
    titleMedium: _style(16, FontWeight.w700),
    titleSmall: _style(14, FontWeight.w700),
    bodyLarge: _style(16, FontWeight.w400),
    bodyMedium: _style(14, FontWeight.w400),
    bodySmall: _style(12, FontWeight.w400),
    labelLarge: _style(14, FontWeight.w700),
    labelMedium: _style(12, FontWeight.w600),
    labelSmall: _style(11, FontWeight.w500),
  );

  static final ThemeData light = _build();

  static ThemeData _build() {
    final base = ThemeData(
      colorScheme: _colors,
      fontFamily: fontFamily,
      textTheme: _text,
      scaffoldBackgroundColor: AppColors.page,
    );
    final text = base.textTheme;
    final mainButton = ButtonStyle(
      backgroundColor: WidgetStateProperty.resolveWith(
        (states) => states.contains(WidgetState.disabled) ? AppColors.header : AppColors.lime,
      ),
      foregroundColor: WidgetStateProperty.resolveWith(
        (states) => states.contains(WidgetState.disabled) ? AppColors.muted : AppColors.ink,
      ),
      elevation: const WidgetStatePropertyAll(0),
      minimumSize: const WidgetStatePropertyAll(_buttonSize),
      padding: const WidgetStatePropertyAll(_buttonPadding),
      shape: const WidgetStatePropertyAll(_buttonShape),
    );
    return base.copyWith(
      appBarTheme: AppBarTheme(
        backgroundColor: AppColors.ink,
        foregroundColor: AppColors.surface,
        elevation: 0,
        scrolledUnderElevation: 0,
        titleTextStyle: text.titleLarge!.copyWith(color: AppColors.surface),
      ),
      filledButtonTheme: FilledButtonThemeData(style: mainButton),
      elevatedButtonTheme: ElevatedButtonThemeData(style: mainButton),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          backgroundColor: AppColors.surface,
          side: const BorderSide(color: AppColors.border),
          minimumSize: _buttonSize,
          padding: _buttonPadding,
          shape: _buttonShape,
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(minimumSize: _buttonSize, shape: _buttonShape),
      ),
      inputDecorationTheme: InputDecorationThemeData(
        filled: true,
        fillColor: AppColors.surface,
        border: _fieldBorder(AppColors.border),
        enabledBorder: _fieldBorder(AppColors.border),
        focusedBorder: _fieldBorder(AppColors.ink, width: 2),
        errorBorder: _fieldBorder(AppColors.red),
        focusedErrorBorder: _fieldBorder(AppColors.red, width: 2),
      ),
      listTileTheme: ListTileThemeData(
        titleTextStyle: text.titleMedium,
        subtitleTextStyle: text.bodyMedium!.copyWith(color: AppColors.muted),
        iconColor: AppColors.muted,
        selectedColor: AppColors.ink,
        selectedTileColor: AppColors.limeSoft,
      ),
      cardTheme: const CardThemeData(
        color: AppColors.surface,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: _cardRadius,
          side: BorderSide(color: AppColors.line),
        ),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: AppColors.surface,
        shape: const RoundedRectangleBorder(borderRadius: _cardRadius),
        titleTextStyle: text.titleLarge,
        contentTextStyle: text.bodyMedium!.copyWith(color: AppColors.muted),
      ),
      popupMenuTheme: PopupMenuThemeData(
        color: AppColors.surface,
        elevation: 8,
        position: PopupMenuPosition.under,
        shape: const RoundedRectangleBorder(borderRadius: _cardRadius),
        labelTextStyle: WidgetStatePropertyAll(text.labelLarge!.copyWith(color: AppColors.ink)),
      ),
      checkboxTheme: CheckboxThemeData(
        fillColor: WidgetStateProperty.resolveWith(
          (states) => states.contains(WidgetState.selected) ? AppColors.lime : AppColors.surface,
        ),
        checkColor: const WidgetStatePropertyAll(AppColors.ink),
        side: const WidgetStateBorderSide.fromMap({
          WidgetState.selected: BorderSide(color: AppColors.ink),
          WidgetState.any: BorderSide(color: AppColors.border),
        }),
      ),
      segmentedButtonTheme: SegmentedButtonThemeData(
        style: ButtonStyle(
          backgroundColor: WidgetStateProperty.resolveWith(
            (states) =>
                states.contains(WidgetState.selected) ? AppColors.limeSoft : AppColors.surface,
          ),
          foregroundColor: const WidgetStatePropertyAll(AppColors.ink),
          side: const WidgetStatePropertyAll(BorderSide(color: AppColors.border)),
          minimumSize: const WidgetStatePropertyAll(_buttonSize),
          padding: const WidgetStatePropertyAll(EdgeInsets.symmetric(horizontal: 8)),
          shape: const WidgetStatePropertyAll(_buttonShape),
        ),
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: AppColors.ink,
        contentTextStyle: text.bodyMedium!.copyWith(color: AppColors.surface),
        actionTextColor: AppColors.lime,
        shape: _buttonShape,
      ),
      bannerTheme: MaterialBannerThemeData(
        backgroundColor: AppColors.amberSoft,
        contentTextStyle: text.bodyMedium,
        dividerColor: Colors.transparent,
      ),
      dividerTheme: const DividerThemeData(color: AppColors.line, space: 1, thickness: 1),
      progressIndicatorTheme: const ProgressIndicatorThemeData(
        color: AppColors.ink,
        linearTrackColor: AppColors.lime,
      ),
    );
  }

  static TextStyle _style(double size, FontWeight weight, {double height = 1.4}) =>
      TextStyle(fontSize: size, fontWeight: weight, height: height, letterSpacing: 0);

  static OutlineInputBorder _fieldBorder(Color color, {double width = 1}) => OutlineInputBorder(
    borderRadius: _radius,
    borderSide: BorderSide(color: color, width: width),
  );
}
