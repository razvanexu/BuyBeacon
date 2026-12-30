import 'package:buy_beacon/models/stock_state.dart';

class ShopLocation {
  final String? shopId;
  final String? companyStoreId;
  final Set<String> _otherIds;
  final String name;
  final double latitude;
  final double longitude;
  final List<String> products;
  final List<String> targetProducts;
  final List<String> chainProducts;
  final String? chainId;
  final String source;
  final String matchConfidence;
  final Map<String, StockState> availability;

  ShopLocation({
    this.shopId,
    this.companyStoreId,
    required this.name,
    required this.latitude,
    required this.longitude,
    required this.products,
    this.targetProducts = const [],
    this.chainProducts = const [],
    this.chainId,
    this.source = 'unknown',
    this.matchConfidence = 'CATEGORY_MATCH',
    this.availability = const {},
    Set<String> otherIds = const {},
  }) : _otherIds = otherIds;

  bool get isOpenStreetMap => source == 'openstreetmap';

  bool get isCompany => source == 'company';

  bool get isChosen => targetProducts.isNotEmpty || chainProducts.isNotEmpty;

  bool isChosenFor(String product) =>
      targetProducts.contains(product) || chainProducts.contains(product);

  bool get hasKnownStock => products.any(availability.containsKey);

  Set<String> get _ids => {?shopId, ?companyStoreId, ..._otherIds};

  String? get mapId => _ids.where((id) => !id.startsWith('store:')).firstOrNull ?? shopId;

  bool hasId(String id) => _ids.contains(id);

  String get key => shopId ?? '${name}_${latitude}_$longitude';

  bool isSameShop(ShopLocation other) =>
      _ids.any(other.hasId) ||
      (name == other.name && latitude == other.latitude && longitude == other.longitude);

  ShopLocation copyWith({
    String? shopId,
    double? latitude,
    double? longitude,
    List<String>? products,
    List<String>? targetProducts,
    List<String>? chainProducts,
    Map<String, StockState>? availability,
  }) {
    return ShopLocation(
      shopId: shopId ?? this.shopId,
      companyStoreId: companyStoreId,
      name: name,
      latitude: latitude ?? this.latitude,
      longitude: longitude ?? this.longitude,
      products: products ?? this.products,
      targetProducts: targetProducts ?? this.targetProducts,
      chainProducts: chainProducts ?? this.chainProducts,
      chainId: chainId,
      source: source,
      matchConfidence: matchConfidence,
      availability: availability ?? this.availability,
      otherIds: _ids,
    );
  }

  factory ShopLocation.fromMap(Map<String, dynamic> map) {
    final availability = map['availability'] as Map<String, dynamic>? ?? const {};
    return ShopLocation(
      shopId: map['shopId'] as String?,
      companyStoreId: map['companyStoreId'] as String?,
      name: map['storeName'] as String,
      latitude: (map['latitude'] as num).toDouble(),
      longitude: (map['longitude'] as num).toDouble(),
      products: List<String>.from(map['products'] as List<dynamic>),
      chainId: map['chainId'] as String?,
      source: map['source'] as String? ?? 'unknown',
      matchConfidence: map['matchConfidence'] as String? ?? 'CATEGORY_MATCH',
      availability: {
        for (final MapEntry(key: product, value: code) in availability.entries)
          product: ?StockState.fromCode(code),
      },
    );
  }
}
