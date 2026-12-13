class GuestLimitException implements Exception {
  final int maxProducts;

  const GuestLimitException(this.maxProducts);

  @override
  String toString() => 'GuestLimitException: $maxProducts';
}
