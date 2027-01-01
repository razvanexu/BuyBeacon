import 'package:buy_beacon/screens/confirm_registration_screen.dart';
import 'package:buy_beacon/screens/register_screen.dart';
import 'package:buy_beacon/screens/reset_password_screen.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_field.dart';
import 'package:buy_beacon/widgets/form_link.dart';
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
  late final Future<bool> _emailOptions;

  @override
  void initState() {
    super.initState();
    _emailOptions = context.read<SessionService>().accountEmailsEnabled();
  }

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

  Future<void> _openReset() async {
    final message = await Navigator.push<String>(
      context,
      MaterialPageRoute(builder: (_) => ResetPasswordScreen(initialEmail: _emailController.text)),
    );
    if (message != null && mounted) Navigator.pop(context, message);
  }

  Future<String?> _login() async {
    final session = context.read<SessionService>();
    final email = _emailController.text.trim().toLowerCase();
    try {
      await session.login(email, _passwordController.text);
      return 'Te-ai conectat.';
    } on ApiException catch (e) {
      if (e.code != ApiException.emailNotConfirmed) rethrow;
      if (!mounted) return null;
      return Navigator.push<String>(
        context,
        MaterialPageRoute(builder: (_) => ConfirmRegistrationScreen(email: email)),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<bool>(
      future: _emailOptions,
      builder: (context, options) => AccountForm(
        title: 'Conectare',
        intro: 'Intră în cont ca să îți folosești lista de cumpărături.',
        submitLabel: 'Conectează-te',
        onSubmit: _login,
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
          if (options.data == true) FormLink('Ai uitat parola?', onPressed: _openReset),
          FormLink('Creează cont', onPressed: _openRegister),
          FormLink('Continuă fără cont', onPressed: () => Navigator.pop(context)),
        ],
      ),
    );
  }
}
