enum ShopPreference {
  closest('Cel mai apropiat', 'Prioritate pentru distanță.'),
  inStock('Cu produsul în stoc', 'Prioritate pentru stoc confirmat în apropiere.');

  static const String question = 'Ce magazin îți arătăm?';

  final String label;
  final String description;

  const ShopPreference(this.label, this.description);
}
