import 'package:buy_beacon/models/product.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const names = {
    'iPhone 15': 'iPhone 15',
    'lapte 1L': 'lapte 1L',
    'Lapte 1,5%': 'Lapte 1,5%',
    'Lapte 3,5 % 1 L': 'Lapte 3,5% 1 L',
    'Cacao (80%)': 'Cacao 80%',
    'Ouă 10 buc.': 'Oua 10 buc',
    '7up 2L': '7up 2L',
    '7 Days': '7 Days',
    '6 x 1,5L apă': '6 x 1,5L apa',
    '1/2 kg carne': '1/2 kg carne',
    'Ulei 5W-30, 4L': 'Ulei 5W-30 4L',
    'Vitamina B12': 'Vitamina B12',
    'Alcool 70%!': 'Alcool 70%',
    '  ?Pâine   (feliată)! ': 'Paine feliata',
    '- cafea': 'cafea',
    'Head & Shoulders 400ml': 'Head Shoulders 400ml',
    'Pampers 4+, 52 buc': 'Pampers 4+ 52 buc',
    'Galaxy S24+': 'Galaxy S24+',
    'Vitamina C + zinc': 'Vitamina C zinc',
    'Lichid parbriz -20°C': 'Lichid parbriz -20°C',
    'Antigel (-35)': 'Antigel -35',
    '-cafea': 'cafea',
  };

  names.forEach((typed, saved) {
    test('"$typed" is saved as "$saved"', () {
      expect(Product.normalizeName(typed), saved);
      expect(Product.normalizeName(saved), saved);
    });
  });

  test('the space between a number and its unit does not make another product', () {
    for (final (first, second) in [
      ('Lapte 1L', 'lapte 1 l'),
      ('Lapte 3,5%', 'LAPTE 3,5 %'),
      ('7 Up', '7up'),
      ('Pâine', 'paine!'),
    ]) {
      expect(Product.nameKey(first), Product.nameKey(second));
    }
    for (final (first, second) in [
      ('Lapte 1L', 'Lapte 2L'),
      ('Lapte 1L', 'Lapte'),
      ('Pampers 4', 'Pampers 4+'),
      ('Lichid parbriz 20', 'Lichid parbriz -20'),
      ('Lapte 1%', 'Lapte 1L'),
    ]) {
      expect(Product.nameKey(first), isNot(Product.nameKey(second)));
    }
  });

  for (final typed in ['', '  ', '?!', '12', ' 12 ?', '100%', '1,5 %']) {
    test('"$typed" is not a product name', () {
      expect(Product.normalizeName(typed), isEmpty);
    });
  }
}
