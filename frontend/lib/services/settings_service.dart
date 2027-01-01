import 'dart:developer';

import 'package:buy_beacon/models/shop_preference.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class SettingsService extends ChangeNotifier {
  static const String _shopPreferenceKey = 'shop_preference';
  static const String _themeModeKey = 'theme_mode';
  static const String _batteryNoticeKey = 'battery_notice_closed';

  final FlutterSecureStorage _storage;

  ShopPreference? _shopPreference;
  bool _mustAskShopPreference = false;
  bool? _isBatteryNoticeClosed;
  ThemeMode? _themeMode;

  SettingsService({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();

  ShopPreference get shopPreference => _shopPreference ?? ShopPreference.closest;

  bool get mustAskShopPreference => _mustAskShopPreference;

  ThemeMode get themeMode => _themeMode ?? ThemeMode.system;

  bool get showsBatteryNotice => _isBatteryNoticeClosed == false;

  Future<void> initialize() async {
    try {
      final saved = await _storage.read(key: _shopPreferenceKey);
      final batteryNotice = await _storage.read(key: _batteryNoticeKey);
      final themeMode = await _storage.read(key: _themeModeKey);
      _isBatteryNoticeClosed ??= batteryNotice != null;
      _themeMode ??= ThemeMode.values.asNameMap()[themeMode];
      if (_shopPreference == null) {
        _shopPreference = ShopPreference.values.asNameMap()[saved];
        _mustAskShopPreference = _shopPreference == null;
      }
      notifyListeners();
    } catch (e, s) {
      log('Could not read the settings.', name: 'SettingsService', error: e, stackTrace: s);
    }
  }

  Future<void> chooseShopPreference(ShopPreference preference) async {
    _shopPreference = preference;
    _mustAskShopPreference = false;
    notifyListeners();
    await _save(_shopPreferenceKey, preference.name);
  }

  Future<void> chooseThemeMode(ThemeMode mode) async {
    _themeMode = mode;
    notifyListeners();
    await _save(_themeModeKey, mode.name);
  }

  Future<void> closeBatteryNotice() async {
    _isBatteryNoticeClosed = true;
    notifyListeners();
    await _save(_batteryNoticeKey, 'true');
  }

  Future<void> _save(String key, String value) async {
    try {
      await _storage.write(key: key, value: value);
    } catch (e, s) {
      log('Could not save the settings.', name: 'SettingsService', error: e, stackTrace: s);
    }
  }
}
