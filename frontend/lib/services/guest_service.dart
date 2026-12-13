import 'dart:developer';
import 'dart:math' as math;

import 'package:buy_beacon/services/api_service.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class GuestService extends ChangeNotifier {
  static const String _idKey = 'guest_id';
  static const String _limitKey = 'guest_max_products';
  static const int _defaultMaxProducts = 3;

  final ApiService _apiService;
  final FlutterSecureStorage _storage;

  int? _knownMaxProducts;
  Future<String>? _id;

  GuestService({ApiService? apiService, FlutterSecureStorage? storage})
    : _apiService = apiService ?? ApiService(),
      _storage = storage ?? const FlutterSecureStorage();

  int get maxProducts => _knownMaxProducts ?? _defaultMaxProducts;

  bool get isLimitKnown => _knownMaxProducts != null;

  Future<String> get id => _id ??= _loadId();

  Future<void> initialize() async {
    try {
      final saved = int.tryParse(await _storage.read(key: _limitKey) ?? '');
      if (saved == null || _knownMaxProducts != null) return;
      _knownMaxProducts = saved;
      notifyListeners();
    } catch (e, s) {
      log('Could not read the guest limit.', name: 'GuestService', error: e, stackTrace: s);
    }
  }

  Future<void> refreshLimit() async {
    try {
      final limit = await _apiService.getMaxGuestProducts();
      if (limit == _knownMaxProducts) return;
      _knownMaxProducts = limit;
      notifyListeners();
      await _storage.write(key: _limitKey, value: '$limit');
    } catch (e, s) {
      log('Could not refresh the guest limit.', name: 'GuestService', error: e, stackTrace: s);
    }
  }

  Future<String> _loadId() async {
    final newId = _randomId();
    try {
      final saved = await _storage.read(key: _idKey);
      if (saved != null) return saved;
      await _storage.write(key: _idKey, value: newId);
    } catch (e, s) {
      log('Could not save the guest ID.', name: 'GuestService', error: e, stackTrace: s);
    }
    return newId;
  }

  String _randomId() {
    final random = math.Random.secure();
    return List.generate(
      16,
      (_) => random.nextInt(256).toRadixString(16).padLeft(2, '0'),
    ).join();
  }
}
