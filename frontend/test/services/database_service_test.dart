import 'dart:io';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  const mega = TargetShop(shopId: 'osm:node:1', name: 'Mega Image', latitude: 44.5, longitude: 26.2);

  final service = DatabaseService();
  late Directory directory;

  setUp(() async {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
    directory = await Directory.systemTemp.createTemp('buybeacon_db');
    await databaseFactory.setDatabasesPath(directory.path);
  });

  tearDown(() async {
    await service.close();
    await directory.delete(recursive: true);
  });

  test('upgrading from version 1 keeps the phone list', () async {
    final old = await openDatabase(
      p.join(directory.path, 'buybeacon.db'),
      version: 1,
      onCreate: (db, _) => db.execute(
        'CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)',
      ),
    );
    await old.insert('products', {'name': 'paine'});
    await old.close();

    expect((await service.getProducts()).single.name, 'paine');
    expect(await service.getAccountProducts('ana'), isEmpty);
  });

  test('upgrading from version 2 keeps the account list', () async {
    final old = await openDatabase(
      p.join(directory.path, 'buybeacon.db'),
      version: 2,
      onCreate: (db, _) async {
        await db.execute(
          'CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)',
        );
        await db.execute(
          'CREATE TABLE account_products('
          'id INTEGER PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL)',
        );
      },
    );
    await old.insert('account_products', {'id': 5, 'owner': 'ana', 'name': 'lapte'});
    await old.close();

    final product = (await service.getAccountProducts('ana')).single;
    expect((product.id, product.name, product.targetShop), (5, 'lapte', null));

    await service.addAccountProduct('ana', Product(id: 5, name: 'lapte', targetShop: mega));
    expect((await service.getAccountProducts('ana')).single.targetShop, mega);
  });

  test('upgrading from version 3 keeps the chosen shop', () async {
    final old = await openDatabase(
      p.join(directory.path, 'buybeacon.db'),
      version: 3,
      onCreate: (db, _) => db.execute(
        'CREATE TABLE account_products('
        'id INTEGER PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL, '
        'target_shop_id TEXT, target_shop_name TEXT, '
        'target_shop_latitude REAL, target_shop_longitude REAL)',
      ),
    );
    await old.insert('account_products', {
      'id': 5,
      'owner': 'ana',
      'name': 'lapte',
      ...TargetShop.toRow(mega),
    });
    await old.close();

    final product = (await service.getAccountProducts('ana')).single;
    expect((product.targetShop, product.targetChain), (mega, null));
  });

  test('the chosen chain survives a restart', () async {
    const lidl = StoreChain(id: 'lidl', name: 'Lidl');
    await service.addAccountProduct('ana', Product(id: 1, name: 'lapte', targetChain: lidl));
    await service.close();

    expect((await service.getAccountProducts('ana')).single.targetChain, lidl);
  });

  test('the chosen shop survives a restart and can be removed', () async {
    await service.replaceAccountProducts('ana', [
      Product(id: 1, name: 'lapte', targetShop: mega),
      Product(id: 2, name: 'cafea'),
    ]);
    await service.close();

    final saved = await service.getAccountProducts('ana');
    expect(saved.map((product) => product.targetShop), [mega, null]);

    await service.addAccountProduct('ana', Product(id: 1, name: 'lapte'));
    final products = await service.getAccountProducts('ana');
    expect(products.map((product) => product.name), ['lapte', 'cafea']);
    expect(products.first.targetShop, isNull);
  });

  test('the account list is separate from the phone list', () async {
    await service.addProduct(Product(name: 'paine'));
    await service.replaceAccountProducts('ana', [Product(id: 40, name: 'lapte')]);
    await service.addAccountProduct('ana', Product(id: 41, name: 'cafea'));
    await service.deleteAccountProduct(40);

    expect((await service.getAccountProducts('ana')).single.name, 'cafea');
    expect((await service.getProducts()).single.name, 'paine');

    await service.clearAccountProducts();
    expect(await service.getAccountProducts('ana'), isEmpty);
    expect(await service.getProducts(), hasLength(1));
  });

  test('a list is visible only to its owner and survives a restart', () async {
    await service.replaceAccountProducts('ana', [Product(id: 1, name: 'lapte')]);
    await service.close();

    expect(await service.getAccountProducts('ana'), hasLength(1));
    expect(await service.getAccountProducts('dan'), isEmpty);

    await service.replaceAccountProducts('dan', [Product(id: 2, name: 'ceai')]);
    expect(await service.getAccountProducts('ana'), isEmpty);
  });
}
