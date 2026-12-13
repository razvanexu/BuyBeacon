import 'package:buy_beacon/screens/register_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_field.dart';
import 'package:buy_beacon/widgets/password_field.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final TextEditingController _emailController = TextEditingController();
  final TextEditingController _passwordController = TextEditingController();

  @override
  void dispose() {
    _emailController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  Future<void> _openRegister() async {
    final message = await Navigator.push<String>(
      context,
      MaterialPageRoute(builder: (_) => const RegisterScreen()),
    );
    if (message != null && mounted) Navigator.pop(context, message);
  }

  @override
  Widget build(BuildContext context) {
    return AccountForm(
      title: 'Conectare',
      submitLabel: 'Conectează-te',
      successMessage: 'Te-ai conectat.',
      onSubmit: () {
        return context.read<SessionService>().login(
          _emailController.text,
          _passwordController.text,
        );
      },
      fields: (submit) => [
        EmailField(controller: _emailController),
        PasswordField(
          controller: _passwordController,
          label: 'Parola',
          validator: validateRequiredPassword,
          onSubmitted: submit,
        ),
      ],
      footer: [
        OutlinedButton(onPressed: _openRegister, child: const Text('Creează cont')),
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Continuă fără cont'),
        ),
      ],
    );
  }
}
