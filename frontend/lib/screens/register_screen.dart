import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_field.dart';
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

  @override
  void dispose() {
    _emailController.dispose();
    _passwordController.dispose();
    _repeatedController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountForm(
      title: 'Cont nou',
      submitLabel: 'Creează cont',
      successMessage: 'Contul a fost creat.',
      onSubmit: () {
        return context.read<SessionService>().register(
          _emailController.text,
          _passwordController.text,
        );
      },
      fields: (submit) => [
        EmailField(controller: _emailController),
        PasswordField(
          controller: _passwordController,
          label: 'Parola',
          validator: validateNewPassword,
          isNew: true,
        ),
        PasswordField(
          controller: _repeatedController,
          label: 'Repetă parola',
          validator: (value) => validateRepeatedPassword(value, _passwordController.text),
          isNew: true,
          onSubmitted: submit,
        ),
        const Text(
          'Deocamdată, o parolă uitată nu poate fi recuperată. Păstreaz-o într-un loc sigur.',
        ),
      ],
    );
  }
}
