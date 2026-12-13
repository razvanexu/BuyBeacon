String productCount(int count) {
  if (count == 1) return 'un produs';
  final lastDigits = count % 100;
  final needsDe = lastDigits == 0 || lastDigits > 19;
  return needsDe ? '$count de produse' : '$count produse';
}
