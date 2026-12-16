import 'dart:convert';
import 'dart:io';

import 'package:buy_beacon/utils/debug_file_logger.dart';
import 'package:path_provider/path_provider.dart';

class NotificationStateStore {
  static const String _fileName = 'notification_state.json';

  final Future<Directory> Function() _directory;
  Future<void> _pendingSave = Future.value();

  NotificationStateStore({Future<Directory> Function()? directory})
    : _directory = directory ?? getApplicationSupportDirectory;

  Future<Set<String>> load() async {
    try {
      final file = await _file();
      if (!await file.exists()) return {};
      return (jsonDecode(await file.readAsString()) as List<dynamic>).cast<String>().toSet();
    } catch (e) {
      DebugFileLogger().log('NotificationStateStore.load failed: $e');
      return {};
    }
  }

  Future<void> save(Set<String> announced) {
    final content = jsonEncode(announced.toList());
    _pendingSave = _pendingSave.then((_) => _write(content));
    return _pendingSave;
  }

  Future<void> _write(String content) async {
    try {
      final file = await _file();
      final temp = File('${file.path}.tmp');
      await temp.writeAsString(content, flush: true);
      await temp.rename(file.path);
    } catch (e) {
      DebugFileLogger().log('NotificationStateStore.save failed: $e');
    }
  }

  Future<File> _file() async => File('${(await _directory()).path}/$_fileName');
}
