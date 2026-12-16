class ShopLocation {
  final String? shopId;
  final String name;
  final double latitude;
  final double longitude;
  final List<String> products;
  final List<String> targetProducts;
  final String source;
  final String matchConfidence;

  ShopLocation({
    this.shopId,
    required this.name,
    required this.latitude,
    required this.longitude,
    required this.products,
    this.targetProducts = const [],
    this.source = 'unknown',
    this.matchConfidence = 'CATEGORY_MATCH',
  });

  bool get isOpenStreetMap => source == 'openstreetmap';

  String get evidenceLabel => 'Magazin potrivit după categorie';

  ShopLocation copyWith({List<String>? products, List<String>? targetProducts}) {
    return ShopLocation(
      shopId: shopId,
      name: name,
      latitude: latitude,
      longitude: longitude,
      products: products ?? this.products,
      targetProducts: targetProducts ?? this.targetProducts,
      source: source,
      matchConfidence: matchConfidence,
    );
  }

  factory ShopLocation.fromMap(Map<String, dynamic> map) {
    return ShopLocation(
      shopId: map['shopId'] as String?,
      name: map['storeName'] as String,
      latitude: (map['latitude'] as num).toDouble(),
      longitude: (map['longitude'] as num).toDouble(),
      products: List<String>.from(map['products'] as List<dynamic>),
      source: map['source'] as String? ?? 'unknown',
      matchConfidence: map['matchConfidence'] as String? ?? 'CATEGORY_MATCH',
    );
  }
}
