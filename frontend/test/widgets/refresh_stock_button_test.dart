import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import '../screens/home_screen_test.mocks.dart';

void main() {
  for (final (refreshed, message) in [
    (StockRefresh.done, 'Stoc actualizat.'),
    (StockRefresh.failed, 'Stocul nu a putut fi actualizat. Verifică internetul.'),
    (StockRefresh.noLocation, 'Nu știm încă unde ești. Încearcă din nou.'),
    (StockRefresh.skipped, null),
  ]) {
    testWidgets('says how the refresh ended ($refreshed)', (tester) async {
      final orchestrator = MockShoppingOrchestrator();
      when(orchestrator.refreshStock()).thenAnswer((_) async => refreshed);
      await tester.pumpWidget(
        Provider<ShoppingOrchestrator>.value(
          value: orchestrator,
          child: const MaterialApp(home: Scaffold(body: RefreshStockButton())),
        ),
      );

      await tester.tap(find.byTooltip('Actualizează stocul'));
      await tester.pumpAndSettle();

      verify(orchestrator.refreshStock()).called(1);
      if (message == null) {
        expect(find.byType(SnackBar), findsNothing);
      } else {
        expect(find.text(message), findsOneWidget);
      }
    });
  }
}
