import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/shop_preference_prompt.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';

void main() {
  late SettingsService settings;

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    settings = SettingsService();
  });

  Future<void> open(WidgetTester tester) => tester.pumpWidget(
    ChangeNotifierProvider<SettingsService>.value(
      value: settings,
      child: const MaterialApp(home: Scaffold(body: ShopPreferencePrompt())),
    ),
  );

  testWidgets('asks once at the first start', (tester) async {
    await open(tester);
    expect(find.text('Ce magazin îți arătăm?'), findsNothing);

    await settings.initialize();
    await tester.pumpAndSettle();
    expect(find.text('Ce magazin îți arătăm?'), findsOneWidget);
    expect(find.text('Cel mai apropiat'), findsOneWidget);
    await tester.tap(find.text('Cu produsul în stoc'));
    await tester.pumpAndSettle();

    expect(find.text('Ce magazin îți arătăm?'), findsNothing);
    expect(settings.shopPreference, ShopPreference.inStock);
  });

  testWidgets('closing the question means the closest shop', (tester) async {
    await settings.initialize();
    await open(tester);
    await tester.pumpAndSettle();

    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();

    expect(find.text('Ce magazin îți arătăm?'), findsNothing);
    final reopened = SettingsService();
    await reopened.initialize();
    expect(reopened.shopPreference, ShopPreference.closest);
    expect(reopened.mustAskShopPreference, isFalse);
  });

  testWidgets('waits until the list is in front', (tester) async {
    await open(tester);
    final navigator = tester.state<NavigatorState>(find.byType(Navigator));
    navigator.push(MaterialPageRoute<void>(builder: (_) => const Scaffold(body: Text('Harta'))));
    await tester.pumpAndSettle();
    await settings.initialize();
    await tester.pumpAndSettle();
    expect(find.text('Ce magazin îți arătăm?'), findsNothing);

    navigator.pop();
    await tester.pumpAndSettle();

    expect(find.text('Ce magazin îți arătăm?'), findsOneWidget);
  });
}
