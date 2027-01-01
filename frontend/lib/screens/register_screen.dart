import 'package:buy_beacon/screens/confirm_registration_screen.dart';
import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_field.dart';
import 'package:buy_beacon/widgets/form_link.dart';
import 'package:buy_beacon/widgets/notice.dart';
import 'package:buy_beacon/widgets/password_field.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final TextEditingController _emailController = TextEditingController();
  final TextEditingController _passwordController = TextEditingController();
  final TextEditingController _repeatedController = TextEditingController();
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
    _repeatedController.dispose();
    super.dispose();
  }

  Future<String?> _register() async {
    final session = context.read<SessionService>();
    final email = _emailController.text.trim().toLowerCase();
    var deliveryFailed = false;
    try {
      if (await session.register(email, _passwordController.text)) {
        return 'Contul a fost creat.';
      }
    } on ApiException catch (e) {
      if (e.code != ApiException.emailUnavailable) rethrow;
      deliveryFailed = true;
    }
    if (!mounted) return null;
    return Navigator.push<String>(
      context,
      MaterialPageRoute(
        builder: (_) => ConfirmRegistrationScreen(email: email, deliveryFailed: deliveryFailed),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<bool>(
      future: _emailOptions,
      builder: (context, options) => AccountForm(
        title: 'Cont nou',
        intro: options.data == true
            ? 'Confirmi adresa de email cu un cod după ce completezi formularul.'
            : null,
        submitLabel: 'Creează cont',
        onSubmit: _register,
        fields: (submit) => [
          EmailField(controller: _emailController),
          PasswordField(
            controller: _passwordController,
            label: 'Parola',
            validator: validateNewPassword,
            isNew: true,
            hint: newPasswordHint,
          ),
          PasswordField(
            controller: _repeatedController,
            label: 'Repetă parola',
            validator: (value) => validateRepeatedPassword(value, _passwordController.text),
            isNew: true,
            onSubmitted: submit,
          ),
          if (options.data == false)
            const Notice(
              'Deocamdată, o parolă uitată nu poate fi recuperată. Păstreaz-o într-un loc sigur.',
              isWarning: true,
            ),
        ],
        footer: [FormLink('Înapoi la conectare', onPressed: () => Navigator.pop(context))],
      ),
    );
  }
}
