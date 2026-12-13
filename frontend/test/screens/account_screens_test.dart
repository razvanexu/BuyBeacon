import 'dart:async';
import 'dart:io';

import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/auth_api_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/widgets/account_button.dart';
import 'package:buy_beacon/widgets/session_expired_banner.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';
import 'package:provider/provider.dart';

import 'account_screens_test.mocks.dart';

@GenerateMocks([AuthApiService])
void main() {
  const email = 'ana@example.com';
  const password = 'parola-buna';

  late MockAuthApiService mockAuthApiService;
  late SessionService session;

  AuthToken token(String value) => AuthToken(value: value, expiresAt: DateTime.utc(2026, 12, 20));

  ApiException error(int status, String code) {
    return ApiException('x', statusCode: status, code: code);
  }

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    mockAuthApiService = MockAuthApiService();
    session = SessionService(authApiService: mockAuthApiService);
    when(mockAuthApiService.login(any, any)).thenAnswer((_) async => token('first'));
    when(mockAuthApiService.register(any, any)).thenAnswer((_) async => token('first'));
  });

  Future<void> openHome(WidgetTester tester) async {
    await tester.pumpWidget(
      ChangeNotifierProvider.value(
        value: session,
        child: MaterialApp(
          home: Scaffold(
            appBar: AppBar(actions: const [AccountButton()]),
            body: const Column(children: [SessionExpiredBanner(), Text('Lista')]),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  Finder button(String label) => find.widgetWithText(FilledButton, label);

  Finder field(String label) => find.widgetWithText(TextFormField, label);

  Future<void> openRegister(WidgetTester tester) async {
    await openHome(tester);
    await tap(tester, find.byType(AccountButton));
    await tap(tester, find.text('Creează cont'));
  }

  Future<void> openChangePassword(WidgetTester tester) async {
    await session.login(email, password);
    await openHome(tester);
    await tap(tester, find.byType(AccountButton));
    await tap(tester, find.text('Schimbă parola'));
  }

  Future<void> fillNewPassword(WidgetTester tester, {String next = 'parola-noua'}) async {
    await tester.enterText(field('Parola actuală'), password);
    await tester.enterText(field('Parola nouă'), next);
    await tester.enterText(field('Repetă parola nouă'), next);
  }

  void answerChangePassword(Future<AuthToken> Function() answer) {
    when(
      mockAuthApiService.changePassword(
        token: anyNamed('token'),
        currentPassword: anyNamed('currentPassword'),
        newPassword: anyNamed('newPassword'),
      ),
    ).thenAnswer((_) => answer());
  }

  group('login', () {
    Future<void> openAndFill(WidgetTester tester) async {
      await openHome(tester);
      await tap(tester, find.byType(AccountButton));
      await tester.enterText(field('Email'), email);
      await tester.enterText(field('Parola'), password);
    }

    testWidgets('returns to the list with a success message', (tester) async {
      await openAndFill(tester);
      await tap(tester, button('Conectează-te'));

      verify(mockAuthApiService.login(email, password)).called(1);
      expect(find.text('Lista'), findsOneWidget);
      expect(find.text('Te-ai conectat.'), findsOneWidget);
      expect(find.byTooltip('Contul meu'), findsOneWidget);
    });

    testWidgets('keeps the form and shows the reason when it fails', (tester) async {
      when(
        mockAuthApiService.login(any, any),
      ).thenAnswer((_) async => throw error(401, 'INVALID_CREDENTIALS'));
      await openAndFill(tester);
      await tap(tester, button('Conectează-te'));

      expect(find.text('Email sau parolă greșită.'), findsOneWidget);
      expect(find.text(email), findsOneWidget);
      expect(button('Conectează-te'), findsOneWidget);
      expect(session.isLoggedIn, isFalse);
    });

    testWidgets('names a missing connection', (tester) async {
      when(
        mockAuthApiService.login(any, any),
      ).thenAnswer((_) async => throw const SocketException('x'));
      await openAndFill(tester);
      await tap(tester, button('Conectează-te'));

      expect(find.textContaining('Verifică internetul'), findsOneWidget);
    });

    testWidgets('a second tap and the back button wait for the answer', (tester) async {
      final answer = Completer<AuthToken>();
      when(mockAuthApiService.login(any, any)).thenAnswer((_) => answer.future);
      await openAndFill(tester);

      await tester.tap(button('Conectează-te'));
      await tester.pump();
      await tester.tap(find.byType(FilledButton));
      await tester.binding.handlePopRoute();
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);

      answer.complete(token('first'));
      await tester.pumpAndSettle();
      verify(mockAuthApiService.login(any, any)).called(1);
      expect(find.text('Te-ai conectat.'), findsOneWidget);
    });

    testWidgets('empty fields are not sent', (tester) async {
      await openHome(tester);
      await tap(tester, find.byType(AccountButton));
      await tap(tester, button('Conectează-te'));

      expect(find.text('Scrie adresa de email.'), findsOneWidget);
      expect(find.text('Scrie parola.'), findsOneWidget);
      verifyNever(mockAuthApiService.login(any, any));
    });

    testWidgets('can be skipped', (tester) async {
      await openHome(tester);
      await tap(tester, find.byType(AccountButton));
      await tap(tester, find.text('Continuă fără cont'));

      expect(find.text('Lista'), findsOneWidget);
      expect(find.byType(SnackBar), findsNothing);
    });

    testWidgets('the password is hidden until asked', (tester) async {
      await openAndFill(tester);
      bool hidden() => tester.widget<EditableText>(find.byType(EditableText).last).obscureText;

      expect(hidden(), isTrue);
      await tap(tester, find.byTooltip('Arată parola'));
      expect(hidden(), isFalse);
    });
  });

  group('registration', () {
    testWidgets('logs the user in and confirms that the account was created', (tester) async {
      await openRegister(tester);
      await tester.enterText(field('Email'), email);
      await tester.enterText(field('Parola'), password);
      await tester.enterText(field('Repetă parola'), password);
      await tap(tester, button('Creează cont'));

      verify(mockAuthApiService.register(email, password)).called(1);
      expect(find.text('Lista'), findsOneWidget);
      expect(find.text('Contul a fost creat.'), findsOneWidget);
      expect(session.isLoggedIn, isTrue);
    });

    testWidgets('invalid fields are not sent', (tester) async {
      await openRegister(tester);
      await tester.enterText(field('Email'), 'ana');
      await tester.enterText(field('Parola'), 'scurta');
      await tester.enterText(field('Repetă parola'), 'alta');
      await tap(tester, button('Creează cont'));

      expect(find.text('Adresa de email nu este validă.'), findsOneWidget);
      expect(find.text('Parola trebuie să aibă cel puțin 8 caractere.'), findsOneWidget);
      expect(find.text('Parolele nu sunt la fel.'), findsOneWidget);
      verifyNever(mockAuthApiService.register(any, any));
    });

    testWidgets('a used email is reported', (tester) async {
      when(
        mockAuthApiService.register(any, any),
      ).thenAnswer((_) async => throw error(409, 'EMAIL_ALREADY_USED'));
      await openRegister(tester);
      await tester.enterText(field('Email'), email);
      await tester.enterText(field('Parola'), password);
      await tester.enterText(field('Repetă parola'), password);
      await tap(tester, button('Creează cont'));

      expect(find.text('Emailul este deja folosit.'), findsOneWidget);
      expect(session.isLoggedIn, isFalse);
    });
  });

  group('account', () {
    testWidgets('shows the email and logs out', (tester) async {
      await session.login(email, password);
      await openHome(tester);
      await tap(tester, find.byType(AccountButton));
      expect(find.text(email), findsOneWidget);

      await tap(tester, find.text('Deconectare'));

      expect(find.text('Te-ai deconectat.'), findsOneWidget);
      expect(find.byTooltip('Conectare'), findsOneWidget);
      expect(session.isLoggedIn, isFalse);
    });

    testWidgets('changes the password', (tester) async {
      answerChangePassword(() async => token('second'));
      await openChangePassword(tester);
      await fillNewPassword(tester);
      await tap(tester, button('Schimbă parola'));

      expect(find.text('Parola a fost schimbată.'), findsOneWidget);
      expect(find.text(email), findsOneWidget);
      expect(session.token, 'second');
    });

    testWidgets('a wrong current password is reported', (tester) async {
      answerChangePassword(() async => throw error(400, 'WRONG_CURRENT_PASSWORD'));
      await openChangePassword(tester);
      await fillNewPassword(tester);
      await tap(tester, button('Schimbă parola'));

      expect(find.text('Parola actuală este greșită.'), findsOneWidget);
      expect(session.token, 'first');
    });

    testWidgets('the same password is not sent', (tester) async {
      await openChangePassword(tester);
      await fillNewPassword(tester, next: password);
      await tap(tester, button('Schimbă parola'));

      expect(find.text('Parola nouă trebuie să fie diferită de cea actuală.'), findsOneWidget);
    });

    testWidgets('a rejected session leads back to the list', (tester) async {
      answerChangePassword(() async => throw error(401, 'LOGIN_REQUIRED'));
      await openChangePassword(tester);
      await fillNewPassword(tester);
      await tap(tester, button('Schimbă parola'));

      expect(find.text('Lista'), findsOneWidget);
      expect(find.byType(MaterialBanner), findsOneWidget);
      expect(session.isLoggedIn, isFalse);
    });
  });

  group('expired session', () {
    Future<void> openExpired(WidgetTester tester) async {
      await session.login(email, password);
      await session.expire('first');
      await openHome(tester);
    }

    testWidgets('the banner can be closed', (tester) async {
      await openExpired(tester);
      expect(find.text('Sesiunea a expirat. Conectează-te din nou.'), findsOneWidget);

      await tap(tester, find.text('Închide'));

      expect(find.byType(MaterialBanner), findsNothing);
      expect(session.hasExpired, isFalse);
    });

    testWidgets('logging in from the banner removes it and shows the message', (tester) async {
      await openExpired(tester);
      await tap(tester, find.text('Conectează-te'));
      await tester.enterText(field('Email'), email);
      await tester.enterText(field('Parola'), password);
      await tap(tester, button('Conectează-te'));

      expect(find.byType(MaterialBanner), findsNothing);
      expect(find.text('Te-ai conectat.'), findsOneWidget);
    });
  });
}
