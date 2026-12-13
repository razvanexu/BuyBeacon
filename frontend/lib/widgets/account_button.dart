import 'package:buy_beacon/screens/account_screen.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class AccountButton extends StatelessWidget {
  const AccountButton({super.key});

  @override
  Widget build(BuildContext context) {
    final isLoggedIn = context.watch<SessionService>().isLoggedIn;
    return IconButton(
      icon: Icon(isLoggedIn ? Icons.account_circle : Icons.account_circle_outlined),
      tooltip: isLoggedIn ? 'Contul meu' : 'Conectare',
      onPressed: () {
        openAndShowResult(context, isLoggedIn ? const AccountScreen() : const LoginScreen());
      },
    );
  }
}
