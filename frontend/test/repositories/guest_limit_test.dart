import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/stock_answer.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/mockito.dart';

import 'product_repository_test.mocks.dart';

void main() {
  final products = [for (var i = 1; i <= 5; i++) Product(id: i, name: 'p$i')];

  late MockApiService api;
  late MockDatabaseService database;
  late MockSessionService session;
  late ProductRepository repository;
  late List<int> searches;
  late int serverLimit;

  setUp(() async {
    FlutterSecureStorage.setMockInitialValues({});
    api = MockApiService();
    database = MockDatabaseService();
    session = MockSessionService();
    searches = [];
    serverLimit = 3;
    when(session.token).thenReturn(null);
    when(session.listOwner).thenReturn(null);
    when(session.expire(any)).thenAnswer((_) async {});
    when(database.addProduct(any)).thenAnswer((_) async => 1);
    when(database.getProducts()).thenAnswer((_) async => products.take(2).toList());
    when(api.getMaxGuestProducts()).thenAnswer((_) async => serverLimit);
    when(
      api.findShops(
        any,
        latitude: anyNamed('latitude'),
        longitude: anyNamed('longitude'),
        guestId: anyNamed('guestId'),
      ),
    ).thenAnswer((call) async {
      final count = (call.positionalArguments.single as List).length;
      searches.add(count);
      if (count > serverLimit) {
        throw ApiException('x', statusCode: 403, code: ApiException.productLimitExceeded);
      }
      return [];
    });
    repository = ProductRepository(
      databaseService: database,
      apiService: api,
      sessionService: session,
      guestService: GuestService(apiService: api),
    );
  });

  test('a deleted product can be put back in its place, even over the limit', () async {
    when(database.getProducts()).thenAnswer((_) async => products.take(4).toList());

    await repository.restoreProduct(products.last);

    final restored = verify(database.addProduct(captureAny)).captured.single as Product;
    expect(restored.id, 5);
  });

  test('a guest searches only for the first products', () async {
    await repository.findShopsForProducts(products);

    final sent = verify(
      api.findShops(captureAny, guestId: argThat(hasLength(32), named: 'guestId')),
    ).captured.single as List<Product>;
    expect(sent.map((product) => product.name), ['p1', 'p2', 'p3']);
  });

  test('a limit raised on the server is used at the next search', () async {
    serverLimit = 4;

    await repository.findShopsForProducts(products);

    expect(searches, [4]);
  });

  test('a limit lowered on the server repeats the search with fewer products', () async {
    serverLimit = 5;
    await repository.findShopsForProducts(products);
    serverLimit = 2;

    await repository.findShopsForProducts(products);

    expect(searches, [5, 5, 2]);
  });

  test('a refused search is not repeated without a lower limit', () async {
    serverLimit = 2;
    when(api.getMaxGuestProducts()).thenAnswer((_) async => throw Exception('x'));

    await expectLater(
      repository.findShopsForProducts(products),
      throwsA(isA<ApiException>()),
    );

    expect(searches, [3]);
  });

  test('a guest asks for the stock of the first products and knows which ones', () async {
    when(
      api.findStock(
        any,
        latitude: anyNamed('latitude'),
        longitude: anyNamed('longitude'),
        guestId: anyNamed('guestId'),
      ),
    ).thenAnswer((call) async {
      final asked = call.positionalArguments.single as List<Product>;
      return StockAnswer(products: asked.map((product) => product.name).toSet());
    });

    final stock = await repository.findStock(products, latitude: 44.45, longitude: 26.07);

    expect(stock.products, {'p1', 'p2', 'p3'});
    expect((await repository.findStock([])).products, isEmpty);
    verify(
      api.findStock(
        any,
        latitude: 44.45,
        longitude: 26.07,
        guestId: argThat(hasLength(32), named: 'guestId'),
      ),
    ).called(1);
  });

  test('an account asks for the stock of all the products', () async {
    when(session.token).thenReturn('jwt');
    when(api.findStock(any, token: 'jwt')).thenAnswer((_) async => const StockAnswer());

    await repository.findStock(products);

    verify(api.findStock(products, token: 'jwt')).called(1);
  });

  test('an account searches for all the products', () async {
    when(session.token).thenReturn('jwt');
    when(api.findShops(any, token: 'jwt')).thenAnswer((_) async => []);

    await repository.findShopsForProducts(products);

    verify(api.findShops(products, token: 'jwt')).called(1);
    expect(searches, isEmpty);
  });

  test('an expired session does not search for chains', () async {
    const lidl = StoreChain(id: 'lidl', name: 'Lidl');
    final cheddar = Product(id: 9, name: 'cheddar', targetChain: lidl);

    expect(await repository.findShopsForProducts([cheddar]), isEmpty);
    await repository.findShopsForProducts([cheddar, products.first]);

    expect(searches, [1]);
  });

  test('an expired session continues with the guest limit', () async {
    when(session.token).thenReturn('jwt');
    when(
      api.findShops(any, token: 'jwt'),
    ).thenAnswer((_) async => throw ApiException('x', statusCode: 401));

    await repository.findShopsForProducts(products);

    expect(searches, [3]);
  });

  test('a guest can add products up to the limit', () async {
    await repository.checkGuestLimit();
    await repository.addProduct(Product(name: 'lapte'));
    verify(database.addProduct(any)).called(1);

    when(database.getProducts()).thenAnswer((_) async => products.take(3).toList());
    final refused = throwsA(
      isA<GuestLimitException>().having((e) => e.maxProducts, 'maxProducts', 3),
    );
    await expectLater(repository.checkGuestLimit(), refused);
    await expectLater(repository.addProduct(Product(name: 'ceai')), refused);
    verifyNever(database.addProduct(any));
  });

  test('a product already saved on the phone is refused', () async {
    for (final name in ['p1', ' P1 ']) {
      await expectLater(
        repository.addProduct(Product(name: name)),
        throwsA(
          isA<ApiException>().having((e) => e.code, 'code', ApiException.productAlreadyInList),
        ),
      );
    }
    verifyNever(database.addProduct(any));
  });

  test('the guest limit does not apply to an account', () async {
    when(session.listOwner).thenReturn('ana@example.com');
    when(database.getProducts()).thenAnswer((_) async => products);

    await repository.checkGuestLimit();

    verifyNever(api.getMaxGuestProducts());
  });
}
