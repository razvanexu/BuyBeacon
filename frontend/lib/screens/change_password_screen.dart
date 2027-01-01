import 'package:buy_beacon/screens/account_code_screen.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
import 'package:buy_beacon/widgets/notice.dart';
import 'package:buy_beacon/widgets/password_field.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class ChangePasswordScreen extends StatefulWidget {
  const ChangePasswordScreen({super.key});

  @override
  State<ChangePasswordScreen> createState() => _ChangePasswordScreenState();
}

class _ChangePasswordScreenState extends State<ChangePasswordScreen> {
  final TextEditingController _currentController = TextEditingController();
  final TextEditingController _newController = TextEditingController();
  final TextEditingController _repeatedController = TextEditingController();

  @override
  void dispose() {
    _currentController.dispose();
    _newController.dispose();
    _repeatedController.dispose();
    super.dispose();
  }

  String? _validateChangedPassword(String? value) {
    if (value == _currentController.text) {
      return 'Parola nouă trebuie să fie diferită de cea actuală.';
    }
    return validateNewPassword(value);
  }

  Future<String?> _changePassword() async {
    final session = context.read<SessionService>();
    final currentPassword = _currentController.text;
    final newPassword = _newController.text;
    final email = session.email;
    final needsCode = await session.beginPasswordChange(currentPassword, newPassword);
    if (!needsCode) return 'Parola a fost schimbată.';
    if (!mounted) return null;
    return Navigator.push<String>(
      context,
      MaterialPageRoute(
        builder: (_) => AccountCodeScreen(
          title: 'Confirmă schimbarea parolei',
          description: 'Introdu codul de 6 cifre primit la $email. Codul este valabil 15 minute.',
          successMessage: 'Parola a fost schimbată.',
          onConfirm: session.confirmPasswordChange,
          onResend: () => session.requestPasswordChangeCode(currentPassword, newPassword),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AccountForm(
      title: 'Schimbă parola',
      submitLabel: 'Schimbă parola',
      onSubmit: _changePassword,
      fields: (submit) => [
        const Notice('Pe celelalte telefoane va trebui să te conectezi din nou.', isWarning: true),
        PasswordField(
          controller: _currentController,
          label: 'Parola actuală',
          validator: validateRequiredPassword,
        ),
        PasswordField(
          controller: _newController,
          label: 'Parola nouă',
          validator: _validateChangedPassword,
          isNew: true,
          hint: newPasswordHint,
        ),
        PasswordField(
          controller: _repeatedController,
          label: 'Repetă parola nouă',
          validator: (value) => validateRepeatedPassword(value, _newController.text),
          isNew: true,
          onSubmitted: submit,
        ),
      ],
    );
  }
}
