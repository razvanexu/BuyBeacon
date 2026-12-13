import 'package:buy_beacon/screens/change_password_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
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
    return Scaffold(
      appBar: AppBar(title: const Text('Contul meu')),
      body: ListView(
        children: [
          ListTile(
            leading: const Icon(Icons.account_circle),
            title: Text(email ?? 'Nu ești conectat.'),
          ),
          if (email != null) ...[
            const Divider(),
            ListTile(
              leading: const Icon(Icons.lock_outline),
              title: const Text('Schimbă parola'),
              onTap: _changePassword,
            ),
            ListTile(
              leading: const Icon(Icons.logout),
              title: const Text('Deconectare'),
              onTap: _logout,
            ),
          ],
        ],
      ),
    );
  }
}
