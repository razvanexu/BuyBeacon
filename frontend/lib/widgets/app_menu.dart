import 'package:buy_beacon/screens/account_screen.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/screens/settings_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:buy_beacon/widgets/stop_app_dialog.dart';
import 'package:buy_beacon/widgets/titled_menu.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class AppMenu extends StatelessWidget {
  const AppMenu({super.key});

  @override
  Widget build(BuildContext context) {
    final isLoggedIn = context.watch<SessionService>().isLoggedIn;
    return TitledMenu(
      title: 'BuyBeacon',
      icon: Icons.menu,
      tooltip: 'Meniu',
      actions: [
        MenuAction('Actualizează stocul', () => refreshStock(context)),
        MenuAction(
          isLoggedIn ? 'Contul meu' : 'Conectare',
          () =>
              openAndShowResult(context, isLoggedIn ? const AccountScreen() : const LoginScreen()),
        ),
        MenuAction('Setări', () => openAndShowResult(context, const SettingsScreen())),
        MenuAction('Oprește BuyBeacon', () => confirmAndStopApp(context), isDangerous: true),
      ],
    );
  }
}
