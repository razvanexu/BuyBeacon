enum ShopPreference {
  closest('Cel mai apropiat'),
  inStock('Cu produsul în stoc');

  static const String question = 'Ce magazin îți arătăm?';

  final String label;

  const ShopPreference(this.label);
}
