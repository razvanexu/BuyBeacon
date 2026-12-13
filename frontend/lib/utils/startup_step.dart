import 'dart:developer';

import 'package:buy_beacon/utils/debug_file_logger.dart';

Future<void> runStartupStep(
  String name,
  Future<void> Function() step, {
  Duration? timeout,
}) async {
  try {
    final running = step();
    await (timeout == null ? running : running.timeout(timeout));
    DebugFileLogger().log('Startup: $name finished');
  } catch (e, s) {
    log('Startup step "$name" failed.', name: 'Startup', error: e, stackTrace: s);
    DebugFileLogger().log('Startup: $name failed: $e');
  }
}
