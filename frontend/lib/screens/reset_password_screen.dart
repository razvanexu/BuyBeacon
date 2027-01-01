import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_code_field.dart';
import 'package:buy_beacon/widgets/email_field.dart';
import 'package:buy_beacon/widgets/form_link.dart';
import 'package:buy_beacon/widgets/password_field.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class ResetPasswordScreen extends StatefulWidget {
  final String initialEmail;

  const ResetPasswordScreen({super.key, this.initialEmail = ''});

  @override
  State<ResetPasswordScreen> createState() => _ResetPasswordScreenState();
}

class _ResetPasswordScreenState extends State<ResetPasswordScreen> {
  late final TextEditingController _emailController;
  final TextEditingController _codeController = TextEditingController();
  final TextEditingController _passwordController = TextEditingController();
  final TextEditingController _repeatedController = TextEditingController();
  String? _requestedEmail;

  @override
  void initState() {
    super.initState();
    _emailController = TextEditingController(text: widget.initialEmail);
  }

  @override
  void dispose() {
    _emailController.dispose();
    _codeController.dispose();
    _passwordController.dispose();
    _repeatedController.dispose();
    super.dispose();
  }

  Future<String?> _submit() async {
    final session = context.read<SessionService>();
    final email = _requestedEmail;
    if (email == null) {
      final requested = _emailController.text.trim().toLowerCase();
      await session.requestPasswordReset(requested);
      if (mounted) setState(() => _requestedEmail = requested);
      return null;
    }

    await session.confirmPasswordReset(email, _codeController.text, _passwordController.text);
    return 'Parola a fost resetată.';
  }

  @override
  Widget build(BuildContext context) {
    final email = _requestedEmail;
    return AccountForm(
      title: email == null ? 'Resetează parola' : 'Alege parola nouă',
      intro: email == null
          ? 'Dacă există un cont cu această adresă, vei primi un cod de resetare.'
          : 'Dacă există un cont, vei primi un cod la $email. Codul este valabil 15 minute.',
      submitLabel: email == null ? 'Trimite codul' : 'Resetează parola',
      onSubmit: _submit,
      onResend: email == null
          ? null
          : () async {
              await context.read<SessionService>().requestPasswordReset(email);
            },
      resendMessage: 'Dacă există un cont, vei primi un cod.',
      footer: [FormLink('Înapoi la conectare', onPressed: () => Navigator.pop(context))],
      fields: (submit) => [
        if (email == null) ...[
          EmailField(controller: _emailController),
        ] else ...[
          EmailCodeField(controller: _codeController),
          PasswordField(
            controller: _passwordController,
            label: 'Parola nouă',
            validator: validateNewPassword,
            isNew: true,
            hint: newPasswordHint,
          ),
          PasswordField(
            controller: _repeatedController,
            label: 'Repetă parola nouă',
            validator: (value) => validateRepeatedPassword(value, _passwordController.text),
            isNew: true,
            onSubmitted: submit,
          ),
        ],
      ],
    );
  }
}
