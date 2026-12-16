import 'dart:io';

import 'package:buy_beacon/services/notification_state_store.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late Directory directory;
  late NotificationStateStore store;

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('notification_state_test');
    store = NotificationStateStore(directory: () async => directory);
  });

  tearDown(() => directory.delete(recursive: true));

  test('loads the last of several overlapping saves', () async {
    expect(await store.load(), isEmpty);

    await Future.wait([
      store.save({'lapte'}),
      store.save({'lapte', 'pâine'}),
    ]);

    final restarted = NotificationStateStore(directory: () async => directory);
    expect(await restarted.load(), {'lapte', 'pâine'});
  });

  test('a corrupt file loads as empty', () async {
    await File('${directory.path}/notification_state.json').writeAsString('["lap');

    expect(await store.load(), isEmpty);
  });
}
