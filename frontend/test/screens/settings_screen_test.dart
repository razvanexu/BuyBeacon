import 'package:buy_beacon/screens/settings_screen.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';

class _FakeLocation extends ChangeNotifier implements LocationService {
  final List<String> calls = [];
  bool? limits = true;

  @override
  bool needsPowerManagerPrompt = false;

  @override
  bool? get hasBatteryLimits => limits;

  @override
  Future<void> refreshSettingsHealth() async => calls.add('check');

  @override
  Future<void> openBatterySettings() async => calls.add('battery');

  @override
  Future<void> openPowerManager() async => calls.add('autostart');

  void setLimits({required bool isLimited}) {
    limits = isLimited;
    notifyListeners();
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  late _FakeLocation location;

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    location = _FakeLocation();
  });

  Future<void> open(WidgetTester tester) => tester.pumpWidget(
    MultiProvider(
      providers: [
        ChangeNotifierProvider<LocationService>.value(value: location),
        ChangeNotifierProvider(create: (_) => SettingsService()),
      ],
      child: const MaterialApp(home: SettingsScreen()),
    ),
  );

  testWidgets('shows the real state of the battery and lets the user change it', (tester) async {
    await open(tester);
    expect(location.calls, ['check']);

    await tester.tap(find.text('Restricții de baterie'));
    expect(location.calls, ['check', 'battery']);

    location.setLimits(isLimited: false);
    await tester.pump();
    expect(find.text('Restricții de baterie'), findsNothing);
    await tester.tap(find.text('Baterie fără restricții'));
    expect(location.calls, ['check', 'battery']);
  });

  testWidgets('automatic start is shown only on the phones that stop apps', (tester) async {
    await open(tester);
    expect(find.text('Pornire automată'), findsNothing);
    expect(find.text('Aplicații recente'), findsNothing);

    location.needsPowerManagerPrompt = true;
    location.setLimits(isLimited: true);
    await tester.pump();
    await tester.tap(find.text('Pornire automată'));

    expect(location.calls.last, 'autostart');
    expect(find.text('Aplicații recente'), findsOneWidget);
  });
}
