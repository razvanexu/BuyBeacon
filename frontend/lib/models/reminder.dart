import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/stock_state.dart';
import 'package:flutter/foundation.dart';

typedef RemindedProduct = ({String announcement, String name, StockState? stock});

class Reminder {
  final String key;
  final String shopKey;
  final String shopName;
  final bool isChosen;
  final CategoryStyle style;
  final List<RemindedProduct> products;

  const Reminder({
    required this.key,
    required this.shopKey,
    required this.shopName,
    required this.isChosen,
    required this.style,
    required this.products,
  });

  Set<String> get announcements => {for (final product in products) product.announcement};

  Reminder withProducts(List<RemindedProduct> products) => Reminder(
    key: key,
    shopKey: shopKey,
    shopName: shopName,
    isChosen: isChosen,
    style: style,
    products: products,
  );

  bool isSameAs(Reminder other) =>
      shopKey == other.shopKey &&
      shopName == other.shopName &&
      isChosen == other.isChosen &&
      style == other.style &&
      listEquals(products, other.products);

  Map<String, dynamic> toJson() => {
    'key': key,
    'shopKey': shopKey,
    'shopName': shopName,
    'isChosen': isChosen,
    'style': style.name,
    'products': [
      for (final product in products)
        {
          'announcement': product.announcement,
          'name': product.name,
          'stock': product.stock?.name,
        },
    ],
  };

  factory Reminder.fromJson(Map<String, dynamic> json) => Reminder(
    key: json['key'] as String,
    shopKey: json['shopKey'] as String,
    shopName: json['shopName'] as String,
    isChosen: json['isChosen'] as bool,
    style: CategoryStyle.values.byName(json['style'] as String),
    products: [
      for (final product in (json['products'] as List<dynamic>).cast<Map<String, dynamic>>())
        (
          announcement: product['announcement'] as String,
          name: product['name'] as String,
          stock: StockState.values.asNameMap()[product['stock']],
        ),
    ],
  );
}
