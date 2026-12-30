import 'dart:async';
import 'dart:io';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/account_list_api_service.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/auth_api_service.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';

class FakeAuthApi extends AuthApiService {
  int _tokens = 0;
  bool requiresConfirmation = false;

  AuthToken _next() => AuthToken(value: 't${++_tokens}', expiresAt: DateTime.utc(2027));

  @override
  Future<AuthToken?> register(String email, String password) async =>
      requiresConfirmation ? null : _next();

  @override
  Future<AuthToken> confirmRegistration(String email, String code) async => _next();

  @override
  Future<AuthToken> login(String email, String password) async => _next();
}

class FakeServerList extends AccountListApiService {
  final List<Product> items = [];
  int _ids = 100;
  int limit = 50;
  bool offline = false;
  int chainRequests = 0;
  int? offlineAfter;
  bool rejectsToken = false;
  Completer<void>? downloadGate;
  void Function()? afterNextDownload;

  void _check() {
    if (offline || offlineAfter == 0) throw const SocketException('offline');
    if (offlineAfter != null) offlineAfter = offlineAfter! - 1;
    if (rejectsToken) {
      throw ApiException('x', statusCode: 401, code: ApiException.loginRequired);
    }
  }

  void put(String name) => items.add(Product(id: ++_ids, name: name));

  @override
  Future<List<Product>> getProducts(String token) async {
    _check();
    final result = [...items];
    await downloadGate?.future;
    afterNextDownload?.call();
    afterNextDownload = null;
    return result;
  }

  @override
  Future<Product> addProduct(String token, String name) async {
    _check();
    if (items.any((item) => item.name == name)) {
      throw ApiException('x', statusCode: 409, code: ApiException.productAlreadyInList);
    }
    if (items.length >= limit) {
      throw ApiException('x', statusCode: 403, code: 'PRODUCT_LIMIT_EXCEEDED');
    }
    put(name);
    return items.last;
  }

  @override
  Future<void> deleteProduct(String token, int id) async {
    _check();
    final before = items.length;
    items.removeWhere((item) => item.id == id);
    if (items.length == before) {
      throw ApiException('x', statusCode: 404, code: ApiException.productNotFound);
    }
  }

  @override
  Future<Product> setTargetShop(String token, int id, String? shopId) async {
    _check();
    final index = items.indexWhere((item) => item.id == id);
    if (index < 0) throw ApiException('x', statusCode: 404, code: ApiException.productNotFound);
    final shop = shopId == null
        ? null
        : TargetShop(shopId: shopId, name: 'Mega Image', latitude: 44.5, longitude: 26.2);
    return items[index] = Product(id: id, name: items[index].name, targetShop: shop);
  }

  @override
  Future<Product> setTargetChain(String token, int id, String? chainId) async {
    _check();
    final index = items.indexWhere((item) => item.id == id);
    if (index < 0) throw ApiException('x', statusCode: 404, code: ApiException.productNotFound);
    final chain = chainId == null ? null : StoreChain(id: chainId, name: 'Lidl');
    return items[index] = Product(id: id, name: items[index].name, targetChain: chain);
  }

  @override
  Future<List<StoreChain>> getChains(String token) async {
    _check();
    chainRequests++;
    return const [StoreChain(id: 'lidl', name: 'Lidl')];
  }
}

class FakeDatabase implements DatabaseService {
  final List<Product> guest = [];
  Map<String, List<Product>> account = {};
  int _ids = 0;

  @override
  Future<int> addProduct(Product product) async {
    guest.add(Product(id: ++_ids, name: product.name));
    return _ids;
  }

  @override
  Future<List<Product>> getProducts() async => [...guest];

  @override
  Future<int> deleteProduct(int id) async {
    guest.removeWhere((product) => product.id == id);
    return 1;
  }

  @override
  Future<List<Product>> getAccountProducts(String owner) async => [...?account[owner]];

  @override
  Future<void> replaceAccountProducts(String owner, List<Product> products) async {
    account = {
      owner: [...products],
    };
  }

  @override
  Future<void> addAccountProduct(String owner, Product product) async {
    final products = account.putIfAbsent(owner, () => []);
    final index = products.indexWhere((saved) => saved.id == product.id);
    index < 0 ? products.add(product) : products[index] = product;
  }

  @override
  Future<void> deleteAccountProduct(int id) async {
    for (final products in account.values) {
      products.removeWhere((product) => product.id == id);
    }
  }

  @override
  Future<void> clearAccountProducts() async => account = {};

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  const email = 'ana@example.com';

  late FakeServerList server;
  late FakeDatabase database;
  late SessionService session;
  late FakeAuthApi auth;
  late ProductProvider provider;
  late int searches;

  List<String> shown() => provider.products.map((product) => product.name).toList();

  List<String> onPhone() => database.guest.map((product) => product.name).toList();

  List<String> onServer() => server.items.map((product) => product.name).toList();

  Future<void> settle() => pumpEventQueue(times: 200);

  Future<void> open() async {
    auth = FakeAuthApi();
    session = SessionService(authApiService: auth);
    await session.initialize();
    provider = ProductProvider(
      productRepository: ProductRepository(
        databaseService: database,
        accountListApiService: server,
        sessionService: session,
      ),
      sessionService: session,
    );
    searches = 0;
    provider.onProductsChanged = () => searches++;
    await provider.loadInitialData();
    await provider.refresh();
  }

  Future<void> register() async {
    await session.register(email, 'parola-buna');
    await settle();
  }

  Future<void> login([String as = email]) async {
    await session.login(as, 'parola-buna');
    await settle();
  }

  setUp(() async {
    FlutterSecureStorage.setMockInitialValues({});
    server = FakeServerList();
    database = FakeDatabase();
    await open();
  });

  group('creating an account', () {
    setUp(() async {
      await provider.addProduct('paine');
      await provider.addProduct('lapte');
    });

    test('keeps the products from the phone', () async {
      await register();

      expect(shown(), ['paine', 'lapte']);
      expect(onServer(), ['paine', 'lapte']);
      expect(onPhone(), isEmpty);
    });

    test('guest products move only once the email is confirmed', () async {
      auth.requiresConfirmation = true;
      expect(await session.register(email, 'parola-buna'), isFalse);
      await settle();
      expect(shown(), ['paine', 'lapte']);
      expect(onPhone(), ['paine', 'lapte']);
      expect(onServer(), isEmpty);

      await session.confirmRegistration(email, '123456');
      await settle();
      expect(shown(), ['paine', 'lapte']);
      expect(onServer(), ['paine', 'lapte']);
      expect(onPhone(), isEmpty);
    });

    test('a move interrupted by the network is finished later', () async {
      server.offlineAfter = 2;
      await register();
      expect(onServer(), ['paine']);
      expect(onPhone(), ['lapte']);

      server.offlineAfter = null;
      await provider.refresh();

      expect(shown(), ['paine', 'lapte']);
      expect(onPhone(), isEmpty);
    });

    test('products over the limit stay on the phone', () async {
      server.limit = 1;
      await register();

      expect(shown(), ['paine']);
      expect(onPhone(), ['lapte']);
    });
  });

  group('choosing a shop', () {
    const mega = StoreChoice.shop('osm:node:1', 'Mega Image');
    const lidl = StoreChoice.chain('lidl', 'Lidl');
    late int milk;

    setUp(() async {
      server.put('lapte');
      milk = server.items.single.id!;
      await login();
      searches = 0;
    });

    test('is saved and searches again', () async {
      await provider.moveProducts([provider.products.single], mega);

      expect(provider.products.single.targetShop?.shopId, 'osm:node:1');
      expect(searches, 1);

      await provider.moveProducts([provider.products.single], const StoreChoice.anywhere());

      expect(provider.products.single.targetShop, isNull);
      expect(searches, 2);
    });

    test('or a chain is saved and searches again', () async {
      await provider.moveProducts([provider.products.single], lidl);

      expect(provider.products.single.targetChain?.name, 'Lidl');
      expect(searches, 1);

      await provider.moveProducts([provider.products.single], const StoreChoice.anywhere());

      expect(provider.products.single.targetChain, isNull);
      expect(searches, 2);
    });

    test('a product added to a store goes straight there, with one search', () async {
      await provider.addProduct('unt', store: lidl);

      expect(provider.products.last.targetChain?.id, 'lidl');
      expect(searches, 1);
    });

    test('a product added without reaching its store stays in the list', () async {
      server.offlineAfter = 1;

      await expectLater(
        provider.addProduct('unt', store: lidl),
        throwsA(isA<ProductAddedWithoutStoreException>()),
      );

      expect(shown(), ['lapte', 'unt']);
      expect(provider.products.last.targetChain, isNull);
    });

    test('many products are moved together, with one search', () async {
      await provider.addProduct('unt', store: lidl);
      searches = 0;

      await provider.moveProducts(provider.products.toList(), mega);

      expect(
        provider.products.map((product) => product.targetShop?.shopId),
        everyElement(mega.shopId),
      );
      expect(provider.products.map((product) => product.targetChain), everyElement(isNull));
      expect(searches, 1);
    });

    test('products with a shop and with a chain can both be moved back', () async {
      await provider.addProduct('unt', store: lidl);
      await provider.moveProducts([provider.products.first], mega);

      await provider.moveProducts(provider.products.toList(), const StoreChoice.anywhere());

      expect(provider.products.map(StoreChoice.of).toSet(), {const StoreChoice.anywhere()});
    });

    test('an interrupted move shows what was moved', () async {
      await provider.addProduct('unt');
      server.offlineAfter = 1;

      await expectLater(
        provider.moveProducts(provider.products.toList(), lidl),
        throwsA(
          isA<ProductsPartlyMovedException>()
              .having((e) => e.moved, 'moved', 1)
              .having((e) => e.total, 'total', 2),
        ),
      );

      expect(provider.products.map((product) => product.targetChain?.id), ['lidl', null]);
    });

    test('a product deleted on another phone does not stop the others', () async {
      await provider.addProduct('unt');
      server.items.removeAt(0);

      await provider.moveProducts(provider.products.toList(), lidl);

      expect(shown(), ['unt']);
      expect(provider.products.single.targetChain?.id, 'lidl');
    });

    test('downloads the chains once, and again only after a failure', () async {
      server.offline = true;
      await expectLater(provider.getChains(), throwsA(isA<SocketException>()));
      server.offline = false;

      await provider.getChains();

      expect((await provider.getChains()).single.id, 'lidl');
      expect(server.chainRequests, 1);
    });

    test('made on another phone is shown after a refresh', () async {
      await server.setTargetShop('', milk, 'osm:node:1');

      await provider.refresh();

      expect(provider.products.single.targetShop?.name, 'Mega Image');
      expect(searches, 1);
    });

    test('without internet changes nothing', () async {
      server.offline = true;

      await expectLater(
        provider.moveProducts([provider.products.single], mega),
        throwsA(isA<SocketException>()),
      );

      expect(provider.products.single.targetShop, isNull);
    });

    test('for a product deleted on another phone removes it here', () async {
      server.items.clear();

      await expectLater(
        provider.moveProducts([provider.products.single], mega),
        throwsA(isA<ApiException>()),
      );

      expect(shown(), isEmpty);
    });
  });

  group('logging in', () {
    test('shows the account list and leaves the phone list untouched', () async {
      await provider.addProduct('paine');
      server.put('cafea');

      await login();

      expect(shown(), ['cafea']);
      expect(onServer(), ['cafea']);
      expect(onPhone(), ['paine']);
    });

    test('logging out brings the phone list back', () async {
      await provider.addProduct('paine');
      server.put('cafea');
      await login();

      await session.logout();
      await settle();

      expect(shown(), ['paine']);
      expect(database.account, isEmpty);
    });

    test('logging out during the download does not show the account list', () async {
      await provider.addProduct('paine');
      server.put('cafea');
      server.downloadGate = Completer();
      await login();
      expect(provider.isInitialized, isFalse);

      await session.logout();
      server.downloadGate!.complete();
      await settle();

      expect(shown(), ['paine']);
      expect(database.account, isEmpty);
    });
  });

  group('moving the phone list after login', () {
    setUp(() async {
      await provider.addProduct('paine');
      await provider.addProduct('lapte');
      server.put('Pâine');
    });

    test('counts only the products missing from the account', () async {
      await login();

      expect(provider.movableGuestProducts, 1);
    });

    test('adds them to the account and empties the phone list', () async {
      server.items.clear();
      server.put('paine');
      await login();

      final refusals = await provider.moveGuestProducts();

      expect(refusals, isEmpty);
      expect(shown(), ['paine', 'lapte']);
      expect(onPhone(), isEmpty);
      expect(provider.movableGuestProducts, 0);
    });

    test('does not add a product again when only the space before the unit differs', () async {
      await provider.addProduct('Ulei 1L');
      server.items.clear();
      server.put('ulei 1 l');
      await login();
      expect(provider.movableGuestProducts, 2);

      await provider.moveGuestProducts();

      expect(shown(), ['ulei 1 l', 'paine', 'lapte']);
      expect(onPhone(), isEmpty);
    });

    test('a product deleted on another phone during the move is not lost', () async {
      server.items.clear();
      server.put('Pâine');
      await login();
      server.afterNextDownload = server.items.clear;

      await provider.moveGuestProducts();

      expect(shown(), ['Pâine', 'lapte']);
      expect(onPhone(), isEmpty);
    });

    test('a product stays on the phone until the server confirms it', () async {
      await login();
      server.offlineAfter = 1;

      await expectLater(provider.moveGuestProducts(), throwsA(isA<SocketException>()));

      expect(onPhone(), ['paine', 'lapte']);
    });

    test('a product that did not fit stays on the phone next to the ones already saved', () async {
      await provider.addProduct('Ulei 1L');
      server.items.clear();
      server.put('ulei 1 l');
      server.limit = 1;
      await login();

      final refusals = await provider.moveGuestProducts();

      expect(refusals, hasLength(2));
      expect(onPhone(), ['paine', 'lapte']);
    });

    test('reports the products that did not fit', () async {
      server.limit = 1;
      await login();

      final refusals = await provider.moveGuestProducts();

      expect(refusals.map((e) => e.code).toSet(), {'PRODUCT_LIMIT_EXCEEDED'});
      expect(onPhone(), hasLength(refusals.length));
    });

    test('an interrupted move shows what was moved and keeps the rest', () async {
      server.items.clear();
      await login();
      server.offlineAfter = 2;

      await expectLater(provider.moveGuestProducts(), throwsA(isA<SocketException>()));
      server.offlineAfter = null;
      await provider.refresh();

      expect(shown(), ['paine']);
      expect(onPhone(), ['lapte']);
    });

    test('refusing keeps the phone list and asks again at the next login', () async {
      await login();
      provider.keepGuestProductsOnPhone();
      expect(provider.movableGuestProducts, 0);
      expect(onPhone(), ['paine', 'lapte']);

      await session.logout();
      await settle();
      await login();
      expect(provider.movableGuestProducts, 1);
    });

    test('is not offered after creating an account or after a restart', () async {
      await register();
      expect(provider.movableGuestProducts, 0);

      await database.addProduct(Product(name: 'unt'));
      await open();
      await settle();
      expect(provider.movableGuestProducts, 0);
    });

    test('is offered again when an expired session is renewed', () async {
      await login();
      provider.keepGuestProductsOnPhone();
      await session.expire(session.token!);
      await settle();
      expect(provider.movableGuestProducts, 0);

      await login();
      expect(provider.movableGuestProducts, 1);
    });
  });

  test('an account created before the list is loaded keeps the phone products', () async {
    await database.addProduct(Product(name: 'paine'));
    session = SessionService(authApiService: FakeAuthApi());
    provider = ProductProvider(
      productRepository: ProductRepository(
        databaseService: database,
        accountListApiService: server,
        sessionService: session,
      ),
      sessionService: session,
    );
    await session.register(email, 'parola-buna');

    await provider.loadInitialData();
    await provider.refresh();

    expect(shown(), ['paine']);
    expect(onPhone(), isEmpty);
  });

  group('the account list', () {
    setUp(() async {
      server.put('cafea');
      await login();
    });

    test('is changed on the server and on the phone', () async {
      await provider.addProduct('lapte');
      expect(shown(), ['cafea', 'lapte']);
      expect(onServer(), ['cafea', 'lapte']);

      await provider.deleteProduct(provider.products.first.id!);
      expect(shown(), ['lapte']);
      expect(onServer(), ['lapte']);
      expect(onPhone(), isEmpty);
    });

    test('is not changed without internet', () async {
      server.offline = true;

      await expectLater(provider.addProduct('lapte'), throwsA(isA<SocketException>()));
      await expectLater(
        provider.deleteProduct(provider.products.first.id!),
        throwsA(isA<SocketException>()),
      );

      expect(shown(), ['cafea']);
      expect(onPhone(), isEmpty);
    });

    test('is available after a restart without internet', () async {
      server.offline = true;
      await open();

      expect(shown(), ['cafea']);
      expect(searches, 1);
    });

    test('picks up changes from another phone', () async {
      server.put('ceai');
      searches = 0;
      await provider.refresh();
      expect(shown(), ['cafea', 'ceai']);
      expect(searches, 1);

      await provider.refresh();
      expect(searches, 1);
    });

    test('a product added on another phone appears when it is refused', () async {
      server.put('ceai');

      await expectLater(provider.addProduct('ceai'), throwsA(isA<ApiException>()));

      expect(shown(), ['cafea', 'ceai']);
    });

    test('a product already deleted elsewhere disappears', () async {
      server.items.clear();
      await provider.deleteProduct(provider.products.first.id!);
      expect(shown(), isEmpty);
    });

    test('stays visible when the session expires, until the notice is closed', () async {
      await database.addProduct(Product(name: 'paine'));
      server.rejectsToken = true;
      await provider.refresh();
      await settle();
      expect(session.hasExpired, isTrue);
      expect(shown(), ['cafea']);

      await open();
      expect(shown(), ['cafea']);

      await session.acknowledgeExpired();
      await settle();
      expect(shown(), ['paine']);
    });

    test('another account does not see it', () async {
      await session.logout();
      server.offline = true;
      await login('dan@example.com');

      expect(shown(), isEmpty);
    });
  });
}
