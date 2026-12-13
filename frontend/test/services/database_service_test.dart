import 'dart:io';

import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/services/database_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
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
