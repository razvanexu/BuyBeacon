import 'package:buy_beacon/screens/account_code_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class ConfirmRegistrationScreen extends StatelessWidget {
  final String email;
  final bool deliveryFailed;

  const ConfirmRegistrationScreen({super.key, required this.email, this.deliveryFailed = false});

  @override
  Widget build(BuildContext context) {
    final session = context.read<SessionService>();
    return AccountCodeScreen(
      title: 'Confirmă emailul',
      description: deliveryFailed
          ? 'Emailul nu a putut fi trimis. Solicită un cod nou la $email.'
          : 'Introdu codul de 6 cifre primit la $email. Codul este valabil 15 minute.',
      successMessage: 'Contul a fost creat.',
      onConfirm: (code) => session.confirmRegistration(email, code),
      onResend: () => session.resendRegistration(email),
      resendMessage: 'Verifică emailul. Dacă nu primești codul, revino la înregistrare.',
    );
  }
}
