import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:flutter/foundation.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

class DatabaseService {
  static final DatabaseService _instance = DatabaseService._internal();

  factory DatabaseService() => _instance;

  DatabaseService._internal();

  static Database? _database;

  Future<Database> get database async {
    if (_database != null) return _database!;
    _database = await _initDb();
    return _database!;
  }

  //initializes DB first time
  Future<Database> _initDb() async {
    final dbPath = await getDatabasesPath();
    final path = p.join(dbPath, 'buybeacon.db');
    return await openDatabase(
      path,
      version: 4,
      onCreate: _onCreate,
      onUpgrade: _onUpgrade,
    );
  }

  //creates DB
  Future<void> _onCreate(Database db, int version) async {
    await db.execute('''CREATE TABLE products(
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL)
    ''');
    await _createAccountProducts(db);
  }

  Future<void> _onUpgrade(Database db, int oldVersion, int newVersion) async {
    if (oldVersion < 2) {
      await _createAccountProducts(db);
      return;
    }
    final newColumns = [
      if (oldVersion < 3) ..._targetShopColumns,
      if (oldVersion < 4) ..._targetChainColumns,
    ];
    for (final column in newColumns) {
      await db.execute('ALTER TABLE account_products ADD COLUMN $column');
    }
  }

  static const List<String> _targetShopColumns = [
    'target_shop_id TEXT',
    'target_shop_name TEXT',
    'target_shop_latitude REAL',
    'target_shop_longitude REAL',
  ];

  static const List<String> _targetChainColumns = [
    'target_chain_id TEXT',
    'target_chain_name TEXT',
  ];

  Future<void> _createAccountProducts(Database db) async {
    await db.execute('''CREATE TABLE account_products(
      id INTEGER PRIMARY KEY,
      owner TEXT NOT NULL,
      name TEXT NOT NULL,
      ${[..._targetShopColumns, ..._targetChainColumns].join(', ')})
    ''');
  }

  @visibleForTesting
  Future<void> close() async {
    await _database?.close();
    _database = null;
  }

  //Create / insert product
  Future<int> addProduct(Product product) async {
    final db = await database;
    return await db.insert('products', product.toMap());
  }

  //read all products
  Future<List<Product>> getProducts() async {
    final db = await database;
    final List<Map<String, dynamic>> maps = await db.query('products');

    return List.generate(maps.length, (i) {
      return Product.fromMap(maps[i]);
    });
  }

  Future<int> deleteProduct(int id) async {
    final db = await database;
    return await db.delete('products', where: 'id =?', whereArgs: [id]);
  }

  Future<List<Product>> getAccountProducts(String owner) async {
    final db = await database;
    final rows = await db.query(
      'account_products',
      where: 'owner = ?',
      whereArgs: [owner],
      orderBy: 'id',
    );
    return rows.map(Product.fromMap).toList();
  }

  Future<void> replaceAccountProducts(String owner, List<Product> products) async {
    final db = await database;
    await db.transaction((txn) async {
      await txn.delete('account_products');
      for (final product in products) {
        await txn.insert('account_products', _accountRow(owner, product));
      }
    });
  }

  Future<void> addAccountProduct(String owner, Product product) async {
    final db = await database;
    await db.insert(
      'account_products',
      _accountRow(owner, product),
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  Map<String, dynamic> _accountRow(String owner, Product product) {
    return {
      ...product.toMap(),
      ...TargetShop.toRow(product.targetShop),
      ...StoreChain.toRow(product.targetChain),
      'owner': owner,
    };
  }

  Future<void> deleteAccountProduct(int id) async {
    final db = await database;
    await db.delete('account_products', where: 'id = ?', whereArgs: [id]);
  }

  Future<void> clearAccountProducts() async {
    final db = await database;
    await db.delete('account_products');
  }
}
