import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/email_code_field.dart';
import 'package:flutter/material.dart';

class AccountCodeScreen extends StatefulWidget {
  final String title;
  final String description;
  final String successMessage;
  final Future<void> Function(String) onConfirm;
  final Future<void> Function() onResend;
  final String resendMessage;

  const AccountCodeScreen({
    super.key,
    required this.title,
    required this.description,
    required this.successMessage,
    required this.onConfirm,
    required this.onResend,
    this.resendMessage = 'Codul a fost retrimis.',
  });

  @override
  State<AccountCodeScreen> createState() => _AccountCodeScreenState();
}

class _AccountCodeScreenState extends State<AccountCodeScreen> {
  final TextEditingController _codeController = TextEditingController();

  @override
  void dispose() {
    _codeController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountForm(
      title: widget.title,
      submitLabel: 'Confirmă',
      onSubmit: () async {
        await widget.onConfirm(_codeController.text);
        return widget.successMessage;
      },
      onResend: () async {
        await widget.onResend();
        _codeController.clear();
      },
      resendMessage: widget.resendMessage,
      fields: (submit) => [
        Text(widget.description),
        EmailCodeField(controller: _codeController, onSubmitted: submit),
      ],
    );
  }
}
