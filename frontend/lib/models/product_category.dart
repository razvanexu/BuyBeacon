class ProductCategory {
  final String? id;
  final String? shopGroup;

  const ProductCategory({required this.id, required this.shopGroup});

  const ProductCategory.missing() : id = null, shopGroup = null;

  bool get isChosen => id != null;

  factory ProductCategory.fromMap(Map<String, dynamic> map) {
    return ProductCategory(
      id: map['categoryId'] as String?,
      shopGroup: map['shopGroup'] as String?,
    );
  }

  @override
  bool operator ==(Object other) =>
      other is ProductCategory && other.id == id && other.shopGroup == shopGroup;

  @override
  int get hashCode => Object.hash(id, shopGroup);

  @override
  String toString() => 'ProductCategory{id: $id, shopGroup: $shopGroup}';
}
