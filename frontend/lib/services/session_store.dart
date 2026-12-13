import 'dart:convert';

import 'package:buy_beacon/models/session.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class StoredSession {
  final Session? session;
  final bool expired;

  const StoredSession({this.session, this.expired = false});
}

class SessionStore {
  static const String _key = 'session';
  static const String _expiredField = 'expired';

  final FlutterSecureStorage _storage;

  SessionStore({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();

  Future<StoredSession> load() async {
    final value = await _storage.read(key: _key);
    if (value == null) return const StoredSession();

    final map = jsonDecode(value) as Map<String, dynamic>;
    if (map[_expiredField] == true) return const StoredSession(expired: true);
    return StoredSession(session: Session.fromMap(map));
  }

  Future<void> save(Session session) {
    return _storage.write(key: _key, value: jsonEncode(session.toMap()));
  }

  Future<void> saveExpired() {
    return _storage.write(key: _key, value: jsonEncode({_expiredField: true}));
  }

  Future<void> clear() => _storage.delete(key: _key);
}
