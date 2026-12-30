enum StockState {
  inStock('IN_STOCK'),
  oldStock('OLD_STOCK'),
  soldHere('SOLD_HERE'),
  notSold(null);

  final String? _code;

  const StockState(this._code);

  static StockState? fromCode(Object? code) {
    if (code == null) return null;
    for (final state in values) {
      if (state._code == code) return state;
    }
    return null;
  }
}
