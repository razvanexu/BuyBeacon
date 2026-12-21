class ShopLocation {
  final String? shopId;
  final String name;
  final double latitude;
  final double longitude;
  final List<String> products;
  final List<String> targetProducts;
  final List<String> chainProducts;
  final String? chainId;
  final String source;
  final String matchConfidence;

  ShopLocation({
    this.shopId,
    required this.name,
    required this.latitude,
    required this.longitude,
    required this.products,
    this.targetProducts = const [],
    this.chainProducts = const [],
    this.chainId,
    this.source = 'unknown',
    this.matchConfidence = 'CATEGORY_MATCH',
  });

  bool get isOpenStreetMap => source == 'openstreetmap';

  bool get isChosen => targetProducts.isNotEmpty || chainProducts.isNotEmpty;

  String get evidenceLabel => matchConfidence == 'CHAIN_MATCH'
      ? 'Magazin din lanțul ales'
      : 'Magazin potrivit după categorie';

  bool isChosenFor(String product) =>
      targetProducts.contains(product) || chainProducts.contains(product);

  ShopLocation copyWith({
    String? shopId,
    List<String>? products,
    List<String>? targetProducts,
    List<String>? chainProducts,
  }) {
    return ShopLocation(
      shopId: shopId ?? this.shopId,
      name: name,
      latitude: latitude,
      longitude: longitude,
      products: products ?? this.products,
      targetProducts: targetProducts ?? this.targetProducts,
      chainProducts: chainProducts ?? this.chainProducts,
      chainId: chainId,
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
      chainId: map['chainId'] as String?,
      source: map['source'] as String? ?? 'unknown',
      matchConfidence: map['matchConfidence'] as String? ?? 'CATEGORY_MATCH',
    );
  }
}
