import 'dart:async';

import 'package:buy_beacon/utils/startup_step.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('a failed step does not stop the next one', () async {
    final done = <String>[];

    await runStartupStep('first', () async => throw Exception('x'));
    await runStartupStep('second', () async => done.add('second'));

    expect(done, ['second']);
  });

  test('a blocked step ends after its time limit', () {
    fakeAsync((async) {
      var ended = false;
      runStartupStep(
        'blocked',
        () => Completer<void>().future,
        timeout: const Duration(seconds: 5),
      ).then((_) => ended = true);

      async.elapse(const Duration(seconds: 4));
      expect(ended, isFalse);
      async.elapse(const Duration(seconds: 1));
      expect(ended, isTrue);
    });
  });
}
