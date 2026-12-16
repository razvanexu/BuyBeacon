class StoreChain {
  final String id;
  final String name;

  const StoreChain({required this.id, required this.name});

  static StoreChain? fromJson(Map<String, dynamic>? json) {
    if (json == null) return null;
    return StoreChain(id: json['id'] as String, name: json['name'] as String);
  }

  static StoreChain? fromRow(Map<String, dynamic> row) {
    if (row['target_chain_id'] == null) return null;
    return StoreChain(
      id: row['target_chain_id'] as String,
      name: row['target_chain_name'] as String,
    );
  }

  static Map<String, dynamic> toRow(StoreChain? chain) {
    return {'target_chain_id': chain?.id, 'target_chain_name': chain?.name};
  }

  @override
  bool operator ==(Object other) =>
      other is StoreChain && other.id == id && other.name == name;

  @override
  int get hashCode => Object.hash(id, name);
}
