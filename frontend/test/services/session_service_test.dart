import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/auth_api_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/session_store.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';

import 'session_service_test.mocks.dart';

class FailingSessionStore extends SessionStore {
  @override
  Future<StoredSession> load() => throw Exception('storage');

  @override
  Future<void> save(session) => throw Exception('storage');
}

@GenerateMocks([AuthApiService])
void main() {
  const email = 'ana@example.com';
  const password = 'parola-buna';
  final expiresAt = DateTime.utc(2026, 12, 20);

  late MockAuthApiService mockAuthApiService;
  late SessionService service;

  AuthToken token(String value) => AuthToken(value: value, expiresAt: expiresAt);

  Future<SessionService> reopen() async {
    final reopened = SessionService(authApiService: mockAuthApiService);
    await reopened.initialize();
    return reopened;
  }

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    mockAuthApiService = MockAuthApiService();
    service = SessionService(authApiService: mockAuthApiService);
    when(mockAuthApiService.login(any, any)).thenAnswer((_) async => token('first'));
  });

  test('starts as a guest', () async {
    await service.initialize();

    expect(service.isLoggedIn, isFalse);
    expect(service.token, isNull);
    expect(service.hasExpired, isFalse);
  });

  test('registration logs the user in and survives a restart', () async {
    when(mockAuthApiService.register(email, password)).thenAnswer((_) async => token('new'));

    await service.register(' Ana@Example.com ', password);

    expect(service.email, email);
    expect(service.token, 'new');
    final reopened = await reopen();
    expect(reopened.email, email);
    expect(reopened.token, 'new');
  });

  test('a failed login keeps the guest mode', () async {
    when(
      mockAuthApiService.login(any, any),
    ).thenAnswer((_) async => throw ApiException('login', statusCode: 401));

    await expectLater(service.login(email, password), throwsA(isA<ApiException>()));

    expect(service.isLoggedIn, isFalse);
    expect((await reopen()).isLoggedIn, isFalse);
  });

  test('the password is not stored', () async {
    await service.login(email, password);

    final stored = await const FlutterSecureStorage().readAll();

    expect(stored.values.join(), isNot(contains(password)));
  });

  test('logout removes the saved session', () async {
    await service.login(email, password);

    await service.logout();

    expect(service.isLoggedIn, isFalse);
    expect((await reopen()).isLoggedIn, isFalse);
    expect((await reopen()).hasExpired, isFalse);
  });

  test('changing the password replaces the token', () async {
    await service.login(email, password);
    when(
      mockAuthApiService.changePassword(
        token: 'first',
        currentPassword: password,
        newPassword: 'parola-noua',
      ),
    ).thenAnswer((_) async => token('second'));

    await service.changePassword(password, 'parola-noua');

    expect(service.token, 'second');
    expect((await reopen()).token, 'second');
  });

  test('a wrong current password keeps the session', () async {
    await service.login(email, password);
    when(
      mockAuthApiService.changePassword(
        token: anyNamed('token'),
        currentPassword: anyNamed('currentPassword'),
        newPassword: anyNamed('newPassword'),
      ),
    ).thenAnswer((_) async => throw ApiException('change', statusCode: 400));

    await expectLater(service.changePassword('x', 'y'), throwsA(isA<ApiException>()));

    expect(service.token, 'first');
  });

  test('changing the password with a rejected token expires the session', () async {
    await service.login(email, password);
    when(
      mockAuthApiService.changePassword(
        token: anyNamed('token'),
        currentPassword: anyNamed('currentPassword'),
        newPassword: anyNamed('newPassword'),
      ),
    ).thenAnswer((_) async => throw ApiException('change', statusCode: 401));

    await expectLater(service.changePassword('x', 'y'), throwsA(isA<ApiException>()));

    expect(service.isLoggedIn, isFalse);
    expect(service.hasExpired, isTrue);
  });

  test('a guest cannot change a password', () async {
    await expectLater(
      service.changePassword('x', 'y'),
      throwsA(isA<ApiException>().having((e) => e.code, 'code', ApiException.loginRequired)),
    );
  });

  test('an expired session is remembered until it is acknowledged', () async {
    await service.login(email, password);

    await service.expire('first');

    expect(service.isLoggedIn, isFalse);
    final reopened = await reopen();
    expect(reopened.hasExpired, isTrue);

    await reopened.acknowledgeExpired();
    expect((await reopen()).hasExpired, isFalse);
  });

  test('a late rejection of an old token does not end the new session', () async {
    await service.login(email, password);
    when(mockAuthApiService.login(any, any)).thenAnswer((_) async => token('second'));
    await service.login(email, password);

    await service.expire('first');

    expect(service.token, 'second');
    expect(service.hasExpired, isFalse);
  });

  test('acknowledging does nothing for a valid session', () async {
    await service.login(email, password);

    await service.acknowledgeExpired();

    expect((await reopen()).token, 'first');
  });

  test('listeners hear about every change', () async {
    var changes = 0;
    service.addListener(() => changes++);

    await service.login(email, password);
    await service.expire('first');
    await service.acknowledgeExpired();

    expect(changes, 3);
  });

  test('storage errors do not block the user', () async {
    service = SessionService(
      authApiService: mockAuthApiService,
      sessionStore: FailingSessionStore(),
    );

    await service.initialize();
    expect(service.isLoggedIn, isFalse);

    await service.login(email, password);
    expect(service.token, 'first');
  });

  test('damaged saved data means guest mode', () async {
    FlutterSecureStorage.setMockInitialValues({'session': '{broken'});

    expect((await reopen()).isLoggedIn, isFalse);
  });
}
