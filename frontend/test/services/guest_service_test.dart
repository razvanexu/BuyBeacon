import 'dart:convert';
import 'dart:io';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  setUp(() => FlutterSecureStorage.setMockInitialValues({}));

  Future<T> answering<T>(http.Response Function(http.Request) answer, Future<T> Function() call) {
    return http.runWithClient(call, () => MockClient((request) async => answer(request)));
  }

  test('uses 3 products until the server answers', () async {
    final guest = GuestService();
    await guest.initialize();

    expect(guest.maxProducts, 3);
    expect(guest.isLimitKnown, isFalse);
  });

  test('keeps the last limit received', () async {
    final guest = GuestService();
    var changes = 0;
    guest.addListener(() => changes++);
    await answering((_) => http.Response('{"maxProducts":7}', 200), () async {
      await guest.refreshLimit();
      await guest.refreshLimit();
    });
    expect(guest.maxProducts, 7);
    expect(changes, 1);

    final reopened = GuestService();
    await reopened.initialize();
    await answering((_) => throw const SocketException('x'), reopened.refreshLimit);
    expect(reopened.maxProducts, 7);
  });

  test('an invalid answer is ignored', () async {
    final guest = GuestService();
    for (final body in ['{}', 'x', '{"maxProducts":"a"}']) {
      await answering((_) => http.Response(body, 200), guest.refreshLimit);
    }
    await answering((_) => http.Response('', 502), guest.refreshLimit);

    expect(guest.isLimitKnown, isFalse);
  });

  test('the ID is random, the same for one installation and different for another', () async {
    final guest = GuestService();
    final ids = await Future.wait([guest.id, guest.id]);
    expect(ids.first, matches(RegExp(r'^[0-9a-f]{32}$')));
    expect(ids.last, ids.first);
    expect(await GuestService().id, ids.first);

    FlutterSecureStorage.setMockInitialValues({});
    expect(await GuestService().id, isNot(ids.first));
  });

  test('the ID is sent only with a guest search', () async {
    final sent = <http.Request>[];
    http.Response answer(http.Request request) {
      sent.add(request);
      return http.Response(jsonEncode([]), 200);
    }

    final products = [Product(name: 'lapte')];
    await answering(answer, () => ApiService().findShops(products, guestId: 'abc'));
    await answering(answer, () => ApiService().findShops(products, token: 'jwt'));

    expect(sent.first.headers['X-Guest-Id'], 'abc');
    expect(sent.last.headers.containsKey('X-Guest-Id'), isFalse);
  });
}
