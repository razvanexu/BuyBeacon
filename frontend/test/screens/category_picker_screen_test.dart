import 'dart:async';
import 'dart:io';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/category_picker_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'home_screen_test.mocks.dart';

void main() {
  const milk = CategoryOption(id: 'fb-2-6-9', name: 'Lapte', parentName: 'Produse lactate');
  const food = CategoryOption(id: 'fb', name: 'Alimentar');
  late MockProductProvider provider;

  setUp(() {
    provider = MockProductProvider();
    when(provider.getMainCategories()).thenAnswer((_) async => [food]);
    when(provider.searchCategories(any)).thenAnswer((_) async => [milk]);
  });

  Future<void> open(WidgetTester tester, String product) async {
    await tester.pumpWidget(
      ChangeNotifierProvider<ProductProvider>.value(
        value: provider,
        child: MaterialApp(home: CategoryPickerScreen(productName: product)),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('searches the product name and shows the main categories below', (tester) async {
    await open(tester, ' lapte ');

    verify(provider.searchCategories('lapte')).called(1);
    expect(tester.widget<TextField>(find.byType(TextField)).controller!.text, isEmpty);
    expect(find.text('în Produse lactate'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('Lapte')).dy,
      lessThan(tester.getTopLeft(find.text('Alimentar')).dy),
    );
  });

  testWidgets('searches once after the typing stops', (tester) async {
    await open(tester, 'x');
    clearInteractions(provider);

    for (final text in ['la', 'lap', 'lapt']) {
      await tester.enterText(find.byType(TextField), text);
      await tester.pump(const Duration(milliseconds: 100));
    }
    await tester.pump(const Duration(milliseconds: 500));

    verify(provider.searchCategories('lapt')).called(1);
    verifyNoMoreInteractions(provider);
  });

  testWidgets('an emptied field shows the suggestions for the product again', (tester) async {
    await open(tester, 'x');
    await tester.enterText(find.byType(TextField), 'cuie');
    await tester.pumpAndSettle(const Duration(milliseconds: 500));
    clearInteractions(provider);

    await tester.enterText(find.byType(TextField), '');
    await tester.pumpAndSettle(const Duration(milliseconds: 500));

    verify(provider.searchCategories('x')).called(1);
  });

  testWidgets('an older answer does not replace a newer one', (tester) async {
    final slow = Completer<List<CategoryOption>>();
    when(provider.searchCategories('a')).thenAnswer((_) => slow.future);
    await tester.pumpWidget(
      ChangeNotifierProvider<ProductProvider>.value(
        value: provider,
        child: const MaterialApp(home: CategoryPickerScreen(productName: 'a')),
      ),
    );
    await tester.enterText(find.byType(TextField), 'lapte');
    await tester.pump(const Duration(milliseconds: 500));
    slow.complete([const CategoryOption(id: 'aa', name: 'Vechi')]);
    await tester.pumpAndSettle();

    expect(find.text('Vechi'), findsNothing);
    expect(find.text('Lapte'), findsOneWidget);
  });

  testWidgets('without suggestions the main categories remain', (tester) async {
    when(provider.searchCategories(any)).thenAnswer((_) async => []);

    await open(tester, 'cabinet veterinar');

    expect(find.text('Nicio sugestie pentru „cabinet veterinar”.'), findsOneWidget);
    expect(find.textContaining('produse din magazine, nu servicii'), findsOneWidget);
    expect(find.text('Alimentar'), findsOneWidget);
  });

  testWidgets('a failed search can be tried again', (tester) async {
    when(provider.searchCategories(any)).thenAnswer((_) async => throw const SocketException('x'));
    await open(tester, 'lapte');
    expect(find.textContaining('Verifică internetul'), findsOneWidget);

    when(provider.searchCategories(any)).thenAnswer((_) async => [milk]);
    await tester.tap(find.text('Reîncearcă'));
    await tester.pumpAndSettle();

    expect(find.text('Lapte'), findsOneWidget);
    expect(find.textContaining('Verifică internetul'), findsNothing);
  });
}
