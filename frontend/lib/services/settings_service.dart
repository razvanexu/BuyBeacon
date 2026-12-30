import 'dart:developer';

import 'package:buy_beacon/models/shop_preference.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class SettingsService extends ChangeNotifier {
  static const String _shopPreferenceKey = 'shop_preference';

  final FlutterSecureStorage _storage;

  ShopPreference? _shopPreference;
  bool _mustAskShopPreference = false;

  SettingsService({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();

  ShopPreference get shopPreference => _shopPreference ?? ShopPreference.closest;

  bool get mustAskShopPreference => _mustAskShopPreference;

  Future<void> initialize() async {
    try {
      final saved = await _storage.read(key: _shopPreferenceKey);
      if (_shopPreference != null) return;
      _shopPreference = ShopPreference.values.asNameMap()[saved];
      _mustAskShopPreference = _shopPreference == null;
      notifyListeners();
    } catch (e, s) {
      log('Could not read the settings.', name: 'SettingsService', error: e, stackTrace: s);
    }
  }

  Future<void> chooseShopPreference(ShopPreference preference) async {
    _shopPreference = preference;
    _mustAskShopPreference = false;
    notifyListeners();
    try {
      await _storage.write(key: _shopPreferenceKey, value: preference.name);
    } catch (e, s) {
      log('Could not save the settings.', name: 'SettingsService', error: e, stackTrace: s);
    }
  }
}
