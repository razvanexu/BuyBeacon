class ProductAddedWithoutStoreException implements Exception {
  final Object cause;

  const ProductAddedWithoutStoreException(this.cause);

  @override
  String toString() => 'ProductAddedWithoutStoreException: $cause';
}

class ProductsPartlyMovedException implements Exception {
  final int moved;
  final int total;
  final Object cause;

  const ProductsPartlyMovedException(this.moved, this.total, this.cause);

  @override
  String toString() => 'ProductsPartlyMovedException: $moved of $total, $cause';
}
