import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:flutter/services.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';

class UnreadableStorage extends Fake implements FlutterSecureStorage {
  @override
  dynamic noSuchMethod(Invocation invocation) => throw PlatformException(code: 'unreadable');
}

void main() {
  setUp(() => FlutterSecureStorage.setMockInitialValues({}));

  test('the closest shop is shown and the user is asked only after the settings are read', () async {
    final settings = SettingsService();
    expect(settings.shopPreference, ShopPreference.closest);
    expect(settings.mustAskShopPreference, isFalse);

    await settings.initialize();

    expect(settings.shopPreference, ShopPreference.closest);
    expect(settings.mustAskShopPreference, isTrue);
  });

  test('the answer is kept and not asked again', () async {
    final settings = SettingsService();
    await settings.initialize();
    var changes = 0;
    settings.addListener(() => changes++);

    await settings.chooseShopPreference(ShopPreference.inStock);
    expect(settings.mustAskShopPreference, isFalse);
    expect(changes, 1);

    final reopened = SettingsService();
    await reopened.initialize();
    expect(reopened.shopPreference, ShopPreference.inStock);
    expect(reopened.mustAskShopPreference, isFalse);
  });

  test('an answer given while the settings are read is not lost', () async {
    FlutterSecureStorage.setMockInitialValues({'shop_preference': 'closest'});
    final settings = SettingsService();
    final reading = settings.initialize();
    final saving = settings.chooseShopPreference(ShopPreference.inStock);
    await Future.wait([reading, saving]);

    expect(settings.shopPreference, ShopPreference.inStock);
  });

  test('without access to the storage the closest shop is shown, without a question', () async {
    final settings = SettingsService(storage: UnreadableStorage());
    await settings.initialize();
    expect(settings.mustAskShopPreference, isFalse);

    await settings.chooseShopPreference(ShopPreference.inStock);
    expect(settings.shopPreference, ShopPreference.inStock);
  });

  test('the theme follows the phone until the user chooses one', () async {
    final settings = SettingsService();
    await settings.initialize();
    expect(settings.themeMode, ThemeMode.system);

    await settings.chooseThemeMode(ThemeMode.dark);

    final reopened = SettingsService();
    await reopened.initialize();
    expect(reopened.themeMode, ThemeMode.dark);
  });
}
