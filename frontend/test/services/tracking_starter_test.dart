import 'dart:async';

import 'package:buy_beacon/services/tracking_starter.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late bool permitted;
  late Future<bool> Function() answer;
  late Future<bool> Function() startResult;
  late int requests;
  late int starts;
  late TrackingStarter starter;

  setUp(() {
    permitted = true;
    answer = () async => false;
    startResult = () async => true;
    requests = 0;
    starts = 0;
    starter = TrackingStarter(
      isPermitted: () async => permitted,
      requestPermission: () {
        requests++;
        return answer();
      },
      start: () {
        starts++;
        return startResult();
      },
    );
  });

  test('asks for nothing when tracking is already allowed', () async {
    await starter.start();

    expect((requests, starts), (0, 1));
  });

  test('starts after the user allows it, not after a refusal', () async {
    permitted = false;
    await starter.start();
    expect((requests, starts), (1, 0));

    answer = () async => true;
    await starter.start();
    expect((requests, starts), (2, 1));
  });

  test('starts once when the user comes back with the permission', () async {
    permitted = false;
    await starter.start();
    await starter.retry();
    expect(starts, 0);

    permitted = true;
    await starter.retry();
    await starter.retry();
    expect((requests, starts), (1, 1));
  });

  test('an unanswered request does not block a later start', () async {
    final pending = Completer<bool>();
    permitted = false;
    answer = () => pending.future;
    final first = starter.start();
    await pumpEventQueue();

    permitted = true;
    await starter.retry();
    expect(starts, 1);

    pending.complete(true);
    await first;
    expect(starts, 1);
  });

  test('a failed start is tried again', () async {
    startResult = () async => false;
    await starter.start();

    startResult = () async => true;
    await starter.retry();
    await starter.retry();
    expect(starts, 2);
  });

  test('simultaneous attempts start only once', () async {
    final slow = Completer<bool>();
    startResult = () => slow.future;
    final attempts = [starter.start(), starter.retry(), starter.retry()];
    await pumpEventQueue();
    slow.complete(true);
    await Future.wait(attempts);

    expect(starts, 1);
  });

  test('does nothing before startup or after a stop', () async {
    await starter.retry();
    expect(starts, 0);

    final pending = Completer<bool>();
    permitted = false;
    answer = () => pending.future;
    final first = starter.start();
    await pumpEventQueue();
    starter.stop();
    pending.complete(true);
    await first;
    permitted = true;
    await starter.retry();
    expect(starts, 0);
  });
}
