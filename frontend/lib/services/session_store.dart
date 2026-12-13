import 'dart:convert';

import 'package:buy_beacon/models/session.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class StoredSession {
  final Session? session;
  final String? expiredEmail;

  const StoredSession({this.session, this.expiredEmail});
}

class SessionStore {
  static const String _key = 'session';
  static const String _expiredField = 'expiredEmail';

  final FlutterSecureStorage _storage;

  SessionStore({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();

  Future<StoredSession> load() async {
    final value = await _storage.read(key: _key);
    if (value == null) return const StoredSession();

    final map = jsonDecode(value) as Map<String, dynamic>;
    final expiredEmail = map[_expiredField];
    if (expiredEmail is String) return StoredSession(expiredEmail: expiredEmail);
    return StoredSession(session: Session.fromMap(map));
  }

  Future<void> save(Session session) {
    return _storage.write(key: _key, value: jsonEncode(session.toMap()));
  }

  Future<void> saveExpired(String email) {
    return _storage.write(key: _key, value: jsonEncode({_expiredField: email}));
  }

  Future<void> clear() => _storage.delete(key: _key);
}
