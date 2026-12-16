import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/store_choice.dart';

Map<StoreChoice, List<Product>> groupByStore(Iterable<Product> products) {
  final groups = <StoreChoice, List<Product>>{};
  for (final product in products) {
    groups.putIfAbsent(StoreChoice.of(product), () => []).add(product);
  }
  const anywhere = StoreChoice.anywhere();
  final withoutStore = groups.remove(anywhere);
  if (withoutStore != null) groups[anywhere] = withoutStore;
  return groups;
}
