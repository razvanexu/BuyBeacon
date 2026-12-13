import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class GuestLimitNotice extends StatelessWidget {
  const GuestLimitNotice({super.key});

  @override
  Widget build(BuildContext context) {
    final guest = context.watch<GuestService>();
    final isLoggedIn = context.watch<SessionService>().isLoggedIn;
    final count = context.watch<ProductProvider>().products.length;
    if (isLoggedIn || !guest.isLimitKnown || count <= guest.maxProducts) {
      return const SizedBox.shrink();
    }
    return ListTile(
      leading: const Icon(Icons.info_outline),
      title: Text(_text(guest.maxProducts)),
    );
  }

  String _text(int maxProducts) {
    final searched = maxProducts == 1 ? 'primul produs' : 'primele $maxProducts din listă';
    return 'Fără cont, magazinele se caută doar pentru $searched. '
        'Conectează-te ca să le cauți pentru toate.';
  }
}
