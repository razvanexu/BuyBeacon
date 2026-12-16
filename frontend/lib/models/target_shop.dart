class TargetShop {
  final String shopId;
  final String name;
  final double latitude;
  final double longitude;

  const TargetShop({
    required this.shopId,
    required this.name,
    required this.latitude,
    required this.longitude,
  });

  static TargetShop? fromJson(Map<String, dynamic>? json) {
    if (json == null) return null;
    return TargetShop(
      shopId: json['shopId'] as String,
      name: json['name'] as String,
      latitude: (json['latitude'] as num).toDouble(),
      longitude: (json['longitude'] as num).toDouble(),
    );
  }

  static TargetShop? fromRow(Map<String, dynamic> row) {
    if (row['target_shop_id'] == null) return null;
    return TargetShop(
      shopId: row['target_shop_id'] as String,
      name: row['target_shop_name'] as String,
      latitude: row['target_shop_latitude'] as double,
      longitude: row['target_shop_longitude'] as double,
    );
  }

  static Map<String, dynamic> toRow(TargetShop? shop) {
    return {
      'target_shop_id': shop?.shopId,
      'target_shop_name': shop?.name,
      'target_shop_latitude': shop?.latitude,
      'target_shop_longitude': shop?.longitude,
    };
  }

  @override
  bool operator ==(Object other) =>
      other is TargetShop &&
      other.shopId == shopId &&
      other.name == name &&
      other.latitude == latitude &&
      other.longitude == longitude;

  @override
  int get hashCode => Object.hash(shopId, name, latitude, longitude);
}
