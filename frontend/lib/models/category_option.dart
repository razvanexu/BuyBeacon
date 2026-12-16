class CategoryOption {
  final String id;
  final String name;
  final String? parentName;

  const CategoryOption({required this.id, required this.name, this.parentName});

  factory CategoryOption.fromMap(Map<String, dynamic> map) {
    return CategoryOption(
      id: map['id'] as String,
      name: map['name'] as String,
      parentName: map['parentName'] as String?,
    );
  }
}
