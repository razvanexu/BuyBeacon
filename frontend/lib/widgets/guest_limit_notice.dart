import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/widgets/notice.dart';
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
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
      child: Notice(
        _text(guest.maxProducts),
        icon: Icons.info_outline,
        actions: [
          TextButton(
            onPressed: () => openAndShowResult(context, const LoginScreen()),
            child: const Text('Conectează-te'),
          ),
        ],
      ),
    );
  }

  String _text(int maxProducts) {
    final searched = maxProducts == 1 ? 'primul produs' : 'primele $maxProducts din listă';
    return 'Fără cont, magazinele se caută doar pentru $searched.';
  }
}
