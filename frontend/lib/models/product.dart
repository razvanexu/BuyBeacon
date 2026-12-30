import 'package:buy_beacon/models/store_chain.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:diacritic/diacritic.dart';

class Product {
  final int? id;
  final String name;
  final TargetShop? targetShop;
  final StoreChain? targetChain;

  Product({this.id, required this.name, this.targetShop, this.targetChain});

  factory Product.fromMap(Map<String, dynamic> map) {
    return Product(
      id: map['id'],
      name: map['name'],
      targetShop: TargetShop.fromRow(map),
      targetChain: StoreChain.fromRow(map),
    );
  }

  Map<String, dynamic> toMap() {
    return {'id': id, 'name': name};
  }

  static final RegExp _spaceBeforePercent = RegExp(r'(?<=\d)\s+(?=%)');
  static final RegExp _spaces = RegExp(r'\s+');
  static final RegExp _spaceAfterNumber = RegExp(r'(?<=\p{N})\s+(?=\p{L})', unicode: true);
  static final RegExp _wordEdges = RegExp(
    r'^(?:(?!-\p{N})[^\p{L}\p{N}])+|(?:(?!(?<=\p{N})\+)[^\p{L}\p{N}%])+$',
    unicode: true,
  );
  static final RegExp _letter = RegExp(r'\p{L}', unicode: true);

  static String normalizeName(String input) {
    final name = removeDiacritics(input)
        .replaceAll(_spaceBeforePercent, '')
        .split(_spaces)
        .map((word) => word.replaceAll(_wordEdges, ''))
        .where((word) => word.isNotEmpty)
        .join(' ');
    return name.contains(_letter) ? name : '';
  }

  static String nameKey(String name) {
    return normalizeName(name).toLowerCase().replaceAll(_spaceAfterNumber, '');
  }

  @override
  String toString() {
    return 'Product{id: $id, name: $name}';
  }
}
