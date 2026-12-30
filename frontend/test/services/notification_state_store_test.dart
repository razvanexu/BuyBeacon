import 'dart:io';

import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/notification_state.dart';
import 'package:buy_beacon/models/reminder.dart';
import 'package:buy_beacon/models/stock_state.dart';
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
    expect((await store.load()).knownAnnouncements, isEmpty);

    await Future.wait([
      store.save(const NotificationState(knownAnnouncements: {'lapte'})),
      store.save(const NotificationState(knownAnnouncements: {'lapte', 'pâine'})),
    ]);

    final restarted = NotificationStateStore(directory: () async => directory);
    expect((await restarted.load()).knownAnnouncements, {'lapte', 'pâine'});
  });

  test('keeps the reminders on screen and the time of the last sounds', () async {
    const reminder = Reminder(
      key: 'target:osm:node:1',
      shopKey: 'osm:node:1',
      shopName: 'Colț',
      isChosen: true,
      style: CategoryStyle.food,
      products: [
        (announcement: 'target:osm:node:1|lapte', name: 'lapte', stock: StockState.notSold),
        (announcement: 'target:osm:node:1|unt', name: 'unt', stock: null),
      ],
    );
    final alert = DateTime(2026, 12, 30, 10, 15);

    await store.save(
      NotificationState(lastAlerts: {'fb-2-6': alert}, reminders: const [reminder]),
    );
    final state = await store.load();

    expect(state.lastAlerts, {'fb-2-6': alert});
    expect(state.reminders.single.isSameAs(reminder), isTrue);
    expect(state.reminders.single.key, reminder.key);
  });

  test('reads the names saved by the previous version', () async {
    await File('${directory.path}/notification_state.json').writeAsString('["lapte","paine"]');

    final state = await store.load();

    expect(state.knownAnnouncements, {'lapte', 'paine'});
    expect(state.reminders, isEmpty);
  });

  test('a corrupt file loads as empty', () async {
    await File('${directory.path}/notification_state.json').writeAsString('["lap');

    expect((await store.load()).knownAnnouncements, isEmpty);
  });
}
