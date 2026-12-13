import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/utils/account_validators.dart';
import 'package:buy_beacon/widgets/account_form.dart';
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

  @override
  Widget build(BuildContext context) {
    return AccountForm(
      title: 'Schimbă parola',
      submitLabel: 'Schimbă parola',
      successMessage: 'Parola a fost schimbată.',
      onSubmit: () {
        return context.read<SessionService>().changePassword(
          _currentController.text,
          _newController.text,
        );
      },
      fields: (submit) => [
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
        ),
        PasswordField(
          controller: _repeatedController,
          label: 'Repetă parola nouă',
          validator: (value) => validateRepeatedPassword(value, _newController.text),
          isNew: true,
          onSubmitted: submit,
        ),
        const Text('Pe celelalte telefoane va trebui să te conectezi din nou.'),
      ],
    );
  }
}
