import 'package:buy_beacon/utils/account_validators.dart';
import 'package:flutter/material.dart';

class EmailField extends StatelessWidget {
  final TextEditingController controller;

  const EmailField({super.key, required this.controller});

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      keyboardType: TextInputType.emailAddress,
      autocorrect: false,
      autofillHints: const [AutofillHints.email],
      textInputAction: TextInputAction.next,
      validator: validateEmail,
      decoration: const InputDecoration(labelText: 'Email', border: OutlineInputBorder()),
    );
  }
}
