import 'package:buy_beacon/screens/change_password_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class AccountScreen extends StatefulWidget {
  const AccountScreen({super.key});

  @override
  State<AccountScreen> createState() => _AccountScreenState();
}

class _AccountScreenState extends State<AccountScreen> {
  Future<void> _changePassword() async {
    final message = await Navigator.push<String>(
      context,
      MaterialPageRoute(builder: (_) => const ChangePasswordScreen()),
    );
    if (message == null || !mounted) return;
    if (context.read<SessionService>().isLoggedIn) {
      showMessage(context, message);
    } else {
      Navigator.pop(context, message);
    }
  }

  Future<void> _logout() async {
    final session = context.read<SessionService>();
    Navigator.pop(context, 'Te-ai deconectat.');
    await session.logout();
  }

  @override
  Widget build(BuildContext context) {
    final email = context.watch<SessionService>().email;
    final theme = Theme.of(context);
    return Scaffold(
      appBar: AppBar(title: const Text('Contul meu')),
      body: ListView(
        padding: const EdgeInsets.symmetric(vertical: 16),
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 4,
                  children: [
                    Text(
                      'Contul tău BuyBeacon',
                      style: theme.textTheme.bodyMedium!.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                    Text(email ?? 'Nu ești conectat.', style: theme.textTheme.titleMedium),
                  ],
                ),
              ),
            ),
          ),
          if (email != null) ...[
            ChoiceTile(
              leading: const Icon(Icons.lock_outline),
              title: 'Schimbă parola',
              trailing: const Padding(
                padding: EdgeInsets.only(right: 8),
                child: Icon(Icons.chevron_right),
              ),
              onTap: _changePassword,
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
              child: OutlinedButton(onPressed: _logout, child: const Text('Deconectare')),
            ),
          ],
        ],
      ),
    );
  }
}
