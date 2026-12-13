import 'dart:async';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/api_service.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mockito/annotations.dart';
import 'package:mockito/mockito.dart';

import 'product_repository_test.mocks.dart';

@GenerateMocks([DatabaseService, ApiService, SessionService])
void main() {
  late ProductRepository productRepository;
  late MockDatabaseService mockDatabaseService;
  late MockApiService mockApiService;

  setUp(() {
    mockDatabaseService = MockDatabaseService();
    mockApiService = MockApiService();
    productRepository = ProductRepository(
      databaseService: mockDatabaseService,
      apiService: mockApiService,
    );
  });

  group('ProductRepository', () {
    test('getAllProducts should call DatabaseService.getProducts', () async {
      //ARRANGE
      when(mockDatabaseService.getProducts()).thenAnswer((_) async => []);

      //ACT
      await productRepository.getAllProducts();

      //ASSERT
      verify(mockDatabaseService.getProducts()).called(1);
    });

    test('addProduct should call DatabaseService.addProduct', () async {
      //ARRANGE
      final product = Product(id: 1, name: 'Test product');
      when(mockDatabaseService.getProducts()).thenAnswer((_) async => []);
      when(mockDatabaseService.addProduct(product)).thenAnswer((_) async => 1);

      //ACT
      await productRepository.addProduct(product);

      //ASSERT
      verify(mockDatabaseService.addProduct(product)).called(1);
    });

    test('deleteProduct should call DatabeseService.deleteProduct', () async {
      //ARRANGE
      when(mockDatabaseService.deleteProduct(1)).thenAnswer((_) async => 1);
      //ACT
      await mockDatabaseService.deleteProduct(1);

      //ASSERT
      verify(mockDatabaseService.deleteProduct(1)).called(1);
    });

    test('findShopsForProducts should call ApiService.findShops', () async {
      //ARRANGE
      final products = [Product(name: 'Test product')];
      when(mockApiService.findShops(products)).thenAnswer((_) async => []);
      //ACT
      await productRepository.findShopsForProducts(products);

      //ASSERT
      verify(mockApiService.findShops(products)).called(1);
    });

    test('findShopsForProducts should return empty list if products are empty', () async {
      //ARRANGE

      //ACT
      final result = await productRepository.findShopsForProducts([]);

      //ASSERT
      expect(result, isEmpty);
      verifyNever(mockApiService.findShops(any));
    });
  });

  group('findShopsForProducts with an account', () {
    final products = [Product(id: 1, name: 'paine')];
    late MockSessionService mockSessionService;

    setUp(() {
      mockSessionService = MockSessionService();
      productRepository = ProductRepository(
        databaseService: mockDatabaseService,
        apiService: mockApiService,
        sessionService: mockSessionService,
      );
      when(mockSessionService.token).thenReturn('jwt');
      when(mockSessionService.expire(any)).thenAnswer((_) async {});
    });

    test('sends the token', () async {
      when(mockApiService.findShops(any, token: 'jwt')).thenAnswer((_) async => []);

      await productRepository.findShopsForProducts(products);

      verify(mockApiService.findShops(products, token: 'jwt')).called(1);
      verifyNever(mockSessionService.expire(any));
    });

    test('expires a rejected session and searches again as a guest', () async {
      final shop = ShopLocation(name: 'Mega', latitude: 1, longitude: 2, products: ['paine']);
      when(
        mockApiService.findShops(any, latitude: 1, longitude: 2, token: 'jwt'),
      ).thenAnswer((_) async => throw ApiException('expired', statusCode: 401));
      when(mockApiService.findShops(any, latitude: 1, longitude: 2)).thenAnswer((_) async => [shop]);

      final result = await productRepository.findShopsForProducts(
        products,
        latitude: 1,
        longitude: 2,
      );

      expect(result, [shop]);
      verify(mockSessionService.expire('jwt')).called(1);
    });

    test('keeps the session when the search fails for another reason', () async {
      when(
        mockApiService.findShops(any, token: 'jwt'),
      ).thenAnswer((_) async => throw ApiException('limit', statusCode: 403));

      await expectLater(
        productRepository.findShopsForProducts(products),
        throwsA(isA<ApiException>()),
      );
      verifyNever(mockSessionService.expire(any));
      verify(mockApiService.findShops(any, token: 'jwt')).called(1);
    });
  });

  group('resolveCategories', () {
    test('returns the category of each product', () async {
      when(mockApiService.getProductCategory('paine')).thenAnswer((_) async => 'supermarket');
      when(mockApiService.getProductCategory('baterie')).thenAnswer((_) async => 'electronics_store');

      final result = await productRepository.resolveCategories(['paine', 'baterie']);

      expect(result, {'paine': 'supermarket', 'baterie': 'electronics_store'});
    });

    test('asks the backend only once per product', () async {
      when(mockApiService.getProductCategory('paine')).thenAnswer((_) async => 'supermarket');

      await productRepository.resolveCategories(['paine', 'paine']);
      await productRepository.resolveCategories(['paine']);

      verify(mockApiService.getProductCategory('paine')).called(1);
    });

    test('falls back to store for an unknown product and asks again next time', () async {
      when(mockApiService.getProductCategory('ceva')).thenAnswer((_) async => null);

      expect(await productRepository.resolveCategories(['ceva']), {'ceva': 'store'});
      await productRepository.resolveCategories(['ceva']);

      verify(mockApiService.getProductCategory('ceva')).called(2);
    });

    test('a failed lookup does not affect the other products and is retried', () async {
      when(mockApiService.getProductCategory('paine')).thenAnswer((_) async => 'supermarket');
      when(mockApiService.getProductCategory('baterie')).thenAnswer((_) async => throw ApiException('down'));

      expect(await productRepository.resolveCategories(['paine', 'baterie']), {
        'paine': 'supermarket',
        'baterie': 'store',
      });

      when(mockApiService.getProductCategory('baterie')).thenAnswer((_) async => 'electronics_store');

      expect(await productRepository.resolveCategories(['baterie']), {'baterie': 'electronics_store'});
    });

    test('falls back to store when the lookup takes longer than 5 seconds', () {
      fakeAsync((async) {
        when(mockApiService.getProductCategory('paine')).thenAnswer((_) => Completer<String?>().future);

        Map<String, String>? result;
        productRepository.resolveCategories(['paine']).then((value) => result = value);

        async.elapse(const Duration(seconds: 4));
        expect(result, isNull);

        async.elapse(const Duration(seconds: 2));
        expect(result, {'paine': 'store'});
      });
    });

    test('saving a category drops the cached value', () async {
      when(mockApiService.getProductCategory('paine')).thenAnswer((_) async => 'store');
      when(mockApiService.saveProductCategory(any, any)).thenAnswer((_) async {});
      await productRepository.resolveCategories(['paine']);

      when(mockApiService.getProductCategory('paine')).thenAnswer((_) async => 'supermarket');
      await productRepository.saveProductCategory('Paine', 'supermarket');

      expect(await productRepository.resolveCategories(['paine']), {'paine': 'supermarket'});
    });
  });
}
