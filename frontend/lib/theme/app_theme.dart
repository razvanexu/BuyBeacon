import 'package:buy_beacon/theme/app_colors.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

abstract final class AppTheme {
  static const fontFamily = 'Manrope';

  static const _radius = BorderRadius.all(Radius.circular(8));
  static const _cardRadius = BorderRadius.all(Radius.circular(12));
  static const _buttonShape = RoundedRectangleBorder(borderRadius: _radius);
  static const _buttonSize = Size(48, 48);
  static const _buttonPadding = EdgeInsets.symmetric(horizontal: 16);

  static const _lightColors = ColorScheme(
    brightness: Brightness.light,
    primary: AppColors.ink,
    onPrimary: AppColors.white,
    primaryContainer: Color(0xFFEAF0F8),
    onPrimaryContainer: AppColors.ink,
    secondary: AppColors.ink,
    onSecondary: AppColors.white,
    secondaryContainer: Color(0xFFEAF9C2),
    onSecondaryContainer: AppColors.ink,
    tertiary: AppColors.lime,
    onTertiary: AppColors.ink,
    tertiaryContainer: Color(0xFFFFF0D0),
    onTertiaryContainer: AppColors.ink,
    error: Color(0xFFA52A25),
    onError: AppColors.white,
    errorContainer: Color(0xFFFBE9E7),
    onErrorContainer: Color(0xFFA52A25),
    surface: AppColors.white,
    onSurface: AppColors.ink,
    onSurfaceVariant: Color(0xFF5D656B),
    surfaceContainerLowest: Color(0xFFF8F9FA),
    surfaceContainerLow: AppColors.white,
    surfaceContainer: AppColors.white,
    surfaceContainerHigh: AppColors.white,
    surfaceContainerHighest: Color(0xFFEFF2F3),
    outline: Color(0xFF7B848C),
    outlineVariant: Color(0xFFDEE2E5),
    inverseSurface: AppColors.ink,
    onInverseSurface: AppColors.white,
    inversePrimary: AppColors.lime,
    surfaceTint: Colors.transparent,
  );

  static const _darkColors = ColorScheme(
    brightness: Brightness.dark,
    primary: Color(0xFFF4F6F7),
    onPrimary: AppColors.ink,
    primaryContainer: Color(0xFF24364A),
    onPrimaryContainer: Color(0xFFEAF0F8),
    secondary: Color(0xFFF4F6F7),
    onSecondary: AppColors.ink,
    secondaryContainer: Color(0xFF34471E),
    onSecondaryContainer: Color(0xFFF4F6F7),
    tertiary: AppColors.lime,
    onTertiary: AppColors.ink,
    tertiaryContainer: Color(0xFF4D3A12),
    onTertiaryContainer: Color(0xFFFFF0D0),
    error: Color(0xFFFF8A80),
    onError: AppColors.ink,
    errorContainer: Color(0xFF4F2321),
    onErrorContainer: Color(0xFFFFD9D5),
    surface: AppColors.ink,
    onSurface: Color(0xFFF4F6F7),
    onSurfaceVariant: Color(0xFFB7BFC4),
    surfaceContainerLowest: Color(0xFF14181B),
    surfaceContainerLow: AppColors.ink,
    surfaceContainer: AppColors.ink,
    surfaceContainerHigh: AppColors.ink,
    surfaceContainerHighest: Color(0xFF343B40),
    outline: Color(0xFF8E959A),
    outlineVariant: Color(0xFF3C4449),
    inverseSurface: Color(0xFF3C4449),
    onInverseSurface: Color(0xFFF4F6F7),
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

  static final ThemeData light = _build(_lightColors);

  static final ThemeData dark = _build(_darkColors);

  static ThemeData _build(ColorScheme colors) {
    final isDark = colors.brightness == Brightness.dark;
    final base = ThemeData(
      colorScheme: colors,
      fontFamily: fontFamily,
      textTheme: _text,
      scaffoldBackgroundColor: colors.surfaceContainerLowest,
    );
    final text = base.textTheme;
    final mainButton = ButtonStyle(
      backgroundColor: WidgetStateProperty.resolveWith(
        (states) =>
            states.contains(WidgetState.disabled) ? colors.surfaceContainerHighest : AppColors.lime,
      ),
      foregroundColor: WidgetStateProperty.resolveWith(
        (states) => states.contains(WidgetState.disabled) ? colors.onSurfaceVariant : AppColors.ink,
      ),
      elevation: const WidgetStatePropertyAll(0),
      minimumSize: const WidgetStatePropertyAll(_buttonSize),
      padding: const WidgetStatePropertyAll(_buttonPadding),
      shape: const WidgetStatePropertyAll(_buttonShape),
    );
    return base.copyWith(
      appBarTheme: AppBarTheme(
        backgroundColor: AppColors.ink,
        foregroundColor: AppColors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
        titleTextStyle: text.titleLarge!.copyWith(color: AppColors.white),
        systemOverlayStyle: SystemUiOverlayStyle(
          statusBarColor: Colors.transparent,
          statusBarBrightness: Brightness.dark,
          statusBarIconBrightness: Brightness.light,
          systemNavigationBarColor: colors.surfaceContainerLowest,
          systemNavigationBarDividerColor: colors.surfaceContainerLowest,
          systemNavigationBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(style: mainButton),
      elevatedButtonTheme: ElevatedButtonThemeData(style: mainButton),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          backgroundColor: colors.surface,
          side: BorderSide(color: colors.outline),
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
        fillColor: colors.surface,
        border: _fieldBorder(colors.outline),
        enabledBorder: _fieldBorder(colors.outline),
        focusedBorder: _fieldBorder(colors.primary, width: 2),
        errorBorder: _fieldBorder(colors.error),
        focusedErrorBorder: _fieldBorder(colors.error, width: 2),
      ),
      listTileTheme: ListTileThemeData(
        titleTextStyle: text.titleMedium,
        subtitleTextStyle: text.bodyMedium!.copyWith(color: colors.onSurfaceVariant),
        iconColor: colors.onSurfaceVariant,
        selectedColor: colors.onSecondaryContainer,
        selectedTileColor: colors.secondaryContainer,
      ),
      cardTheme: CardThemeData(
        color: colors.surface,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: _cardRadius,
          side: BorderSide(color: colors.outlineVariant),
        ),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: colors.surface,
        shape: const RoundedRectangleBorder(borderRadius: _cardRadius),
        titleTextStyle: text.titleLarge,
        contentTextStyle: text.bodyMedium!.copyWith(color: colors.onSurfaceVariant),
      ),
      popupMenuTheme: PopupMenuThemeData(
        color: colors.surface,
        elevation: 8,
        position: PopupMenuPosition.under,
        shape: RoundedRectangleBorder(
          borderRadius: _cardRadius,
          side: BorderSide(color: colors.outlineVariant),
        ),
        labelTextStyle: WidgetStatePropertyAll(text.labelLarge!.copyWith(color: colors.onSurface)),
      ),
      checkboxTheme: CheckboxThemeData(
        fillColor: WidgetStateProperty.resolveWith(
          (states) => states.contains(WidgetState.selected) ? AppColors.lime : colors.surface,
        ),
        checkColor: const WidgetStatePropertyAll(AppColors.ink),
        side: WidgetStateBorderSide.fromMap({
          WidgetState.selected: const BorderSide(color: AppColors.ink),
          WidgetState.any: BorderSide(color: colors.outline),
        }),
      ),
      segmentedButtonTheme: SegmentedButtonThemeData(
        style: ButtonStyle(
          backgroundColor: WidgetStateProperty.resolveWith(
            (states) =>
                states.contains(WidgetState.selected) ? colors.secondaryContainer : colors.surface,
          ),
          foregroundColor: WidgetStatePropertyAll(colors.onSurface),
          side: WidgetStatePropertyAll(BorderSide(color: colors.outline)),
          minimumSize: const WidgetStatePropertyAll(_buttonSize),
          padding: const WidgetStatePropertyAll(EdgeInsets.symmetric(horizontal: 8)),
          shape: const WidgetStatePropertyAll(_buttonShape),
        ),
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: colors.inverseSurface,
        contentTextStyle: text.bodyMedium!.copyWith(color: colors.onInverseSurface),
        actionTextColor: colors.inversePrimary,
        shape: _buttonShape,
      ),
      dividerTheme: DividerThemeData(color: colors.outlineVariant, space: 1, thickness: 1),
      progressIndicatorTheme: ProgressIndicatorThemeData(color: colors.onSurface),
    );
  }

  static TextStyle _style(double size, FontWeight weight, {double height = 1.4}) =>
      TextStyle(fontSize: size, fontWeight: weight, height: height, letterSpacing: 0);

  static OutlineInputBorder _fieldBorder(Color color, {double width = 1}) => OutlineInputBorder(
    borderRadius: _radius,
    borderSide: BorderSide(color: color, width: width),
  );
}
