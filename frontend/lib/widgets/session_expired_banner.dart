import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class SessionExpiredBanner extends StatelessWidget {
  const SessionExpiredBanner({super.key});

  @override
  Widget build(BuildContext context) {
    final session = context.watch<SessionService>();
    if (!session.hasExpired) return const SizedBox.shrink();

    return MaterialBanner(
      content: const Text('Sesiunea a expirat. Conectează-te din nou.'),
      leading: const Icon(Icons.account_circle_outlined),
      actions: [
        TextButton(onPressed: session.acknowledgeExpired, child: const Text('Închide')),
        TextButton(
          onPressed: () => openAndShowResult(context, const LoginScreen()),
          child: const Text('Conectează-te'),
        ),
      ],
    );
  }
}
