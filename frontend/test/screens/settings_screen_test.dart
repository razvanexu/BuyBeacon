import 'package:buy_beacon/screens/settings_screen.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/segment_label.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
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

  Future<void> open(WidgetTester tester, {Size size = const Size(400, 900)}) async {
    tester.view
      ..physicalSize = size
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<LocationService>.value(value: location),
          ChangeNotifierProvider(create: (_) => SettingsService()),
        ],
        child: const MaterialApp(home: SettingsScreen()),
      ),
    );
  }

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

  testWidgets('the theme can be chosen', (tester) async {
    await open(tester);

    await tester.tap(find.text('Întunecat'));
    await tester.pump();

    final context = tester.element(find.byType(SettingsScreen));
    expect(context.read<SettingsService>().themeMode, ThemeMode.dark);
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

  testWidgets('everything fits on a narrow screen with large text', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    location.needsPowerManagerPrompt = true;
    await open(tester, size: const Size(320, 640));

    Future<void> scrollTo(String text) =>
        tester.scrollUntilVisible(find.text(text), 200, scrollable: find.byType(Scrollable).first);

    await scrollTo('Ca telefonul');
    for (final label in ['Ca telefonul', 'Luminos', 'Întunecat']) {
      final text = tester.renderObject<RenderParagraph>(find.text(label));
      expect(text.size.height, lessThan(text.getMaxIntrinsicHeight(double.infinity) + 1));
      final shown = tester.getRect(
        find.ancestor(of: find.text(label), matching: find.byType(SegmentLabel)),
      );
      expect(shown.right, lessThanOrEqualTo(320));
    }
    await scrollTo('Aplicații recente');
  });
}
