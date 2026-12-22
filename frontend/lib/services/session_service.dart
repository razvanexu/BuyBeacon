import 'dart:developer';

import 'package:buy_beacon/models/session.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/auth_api_service.dart';
import 'package:buy_beacon/services/session_store.dart';
import 'package:flutter/foundation.dart';

class SessionService extends ChangeNotifier {
  final AuthApiService _authApiService;
  final SessionStore _sessionStore;

  Session? _session;
  String? _expiredEmail;
  bool _isNewAccount = false;

  SessionService({AuthApiService? authApiService, SessionStore? sessionStore})
    : _authApiService = authApiService ?? AuthApiService(),
      _sessionStore = sessionStore ?? SessionStore();

  bool get isLoggedIn => _session != null;

  String? get email => _session?.email;

  String? get token => _session?.token;

  bool get isNewAccount => _isNewAccount;

  bool get hasExpired => _expiredEmail != null;

  String? get listOwner => _session?.email ?? _expiredEmail;

  Future<void> initialize() async {
    try {
      final stored = await _sessionStore.load();
      if (_session != null) return;
      _session = stored.session;
      _expiredEmail = stored.expiredEmail;
      notifyListeners();
    } catch (e, s) {
      log('Could not read the saved session.', name: 'SessionService', error: e, stackTrace: s);
    }
  }

  Future<bool> register(String email, String password) async {
    final cleanEmail = email.trim().toLowerCase();
    final token = await _authApiService.register(cleanEmail, password);
    if (token == null) return false;
    _isNewAccount = true;
    await _start(cleanEmail, token);
    return true;
  }

  Future<bool> accountEmailsEnabled() => _authApiService.accountEmailsEnabled();

  Future<void> confirmRegistration(String email, String code) async {
    final cleanEmail = email.trim().toLowerCase();
    final token = await _authApiService.confirmRegistration(cleanEmail, code);
    _isNewAccount = true;
    await _start(cleanEmail, token);
  }

  Future<void> resendRegistration(String email) =>
      _authApiService.resendRegistration(email.trim().toLowerCase());

  Future<void> requestPasswordReset(String email) =>
      _authApiService.requestPasswordReset(email.trim().toLowerCase());

  Future<void> confirmPasswordReset(String email, String code, String newPassword) async {
    final cleanEmail = email.trim().toLowerCase();
    final token = await _authApiService.confirmPasswordReset(cleanEmail, code, newPassword);
    _isNewAccount = false;
    await _start(cleanEmail, token);
  }

  Future<void> login(String email, String password) async {
    final cleanEmail = email.trim().toLowerCase();
    final token = await _authApiService.login(cleanEmail, password);
    _isNewAccount = false;
    await _start(cleanEmail, token);
  }

  Future<void> changePassword(String currentPassword, String newPassword) async {
    await _withSession((current) async {
      final token = await _authApiService.changePassword(
        token: current.token,
        currentPassword: currentPassword,
        newPassword: newPassword,
      );
      await _start(current.email, token);
    });
  }

  Future<bool> beginPasswordChange(String currentPassword, String newPassword) async {
    try {
      await requestPasswordChangeCode(currentPassword, newPassword);
      return true;
    } on ApiException catch (e) {
      if (e.code != ApiException.featureDisabled && e.statusCode != 404) rethrow;
      await changePassword(currentPassword, newPassword);
      return false;
    }
  }

  Future<void> requestPasswordChangeCode(String currentPassword, String newPassword) {
    return _withSession((current) {
      return _authApiService.requestPasswordChangeCode(
        token: current.token,
        currentPassword: currentPassword,
        newPassword: newPassword,
      );
    });
  }

  Future<void> confirmPasswordChange(String code) {
    return _withSession((current) async {
      final token = await _authApiService.confirmPasswordChange(token: current.token, code: code);
      await _start(current.email, token);
    });
  }

  Future<void> _withSession(Future<void> Function(Session current) operation) async {
    final current = _session;
    if (current == null) {
      throw ApiException('Not logged in', statusCode: 401, code: ApiException.loginRequired);
    }
    try {
      await operation(current);
    } on ApiException catch (e) {
      if (e.statusCode == 401) await expire(current.token);
      rethrow;
    }
  }

  Future<void> logout() async {
    _session = null;
    _expiredEmail = null;
    notifyListeners();
    await _persist(_sessionStore.clear);
  }

  Future<void> expire(String rejectedToken) async {
    final current = _session;
    if (current == null || current.token != rejectedToken) return;
    _session = null;
    _expiredEmail = current.email;
    notifyListeners();
    await _persist(() => _sessionStore.saveExpired(current.email));
  }

  Future<void> acknowledgeExpired() async {
    if (!hasExpired) return;
    _expiredEmail = null;
    notifyListeners();
    await _persist(_sessionStore.clear);
  }

  Future<void> _start(String email, AuthToken token) async {
    final session = Session(token: token.value, email: email, expiresAt: token.expiresAt);
    _session = session;
    _expiredEmail = null;
    notifyListeners();
    await _persist(() => _sessionStore.save(session));
  }

  Future<void> _persist(Future<void> Function() write) async {
    try {
      await write();
    } catch (e, s) {
      log('Could not save the session.', name: 'SessionService', error: e, stackTrace: s);
    }
  }
}
