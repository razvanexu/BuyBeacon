import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/services/location_unavailable_exception.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

const String stockNotRefreshedMessage =
    'Stocul nu a putut fi actualizat. Verifică internetul.';

class RefreshStockButton extends StatefulWidget {
  const RefreshStockButton({super.key});

  @override
  State<RefreshStockButton> createState() => _RefreshStockButtonState();
}

class _RefreshStockButtonState extends State<RefreshStockButton> {
  bool _refreshing = false;

  Future<void> _refresh() async {
    setState(() => _refreshing = true);
    final refreshed = await context.read<ShoppingOrchestrator>().refreshStock();
    if (!mounted) return;
    setState(() => _refreshing = false);
    final message = switch (refreshed) {
      StockRefresh.done => 'Stoc actualizat.',
      StockRefresh.failed => stockNotRefreshedMessage,
      StockRefresh.noLocation => errorMessage(const LocationUnavailableException()),
      StockRefresh.skipped => null,
    };
    if (message != null) showMessage(context, message);
  }

  @override
  Widget build(BuildContext context) {
    return IconButton(
      icon: const Icon(Icons.refresh),
      tooltip: 'Actualizează stocul',
      onPressed: _refreshing ? null : _refresh,
    );
  }
}
