import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class EmailCodeField extends StatelessWidget {
  final TextEditingController controller;
  final VoidCallback? onSubmitted;

  const EmailCodeField({super.key, required this.controller, this.onSubmitted});

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      keyboardType: TextInputType.number,
      autofillHints: const [AutofillHints.oneTimeCode],
      inputFormatters: [
        FilteringTextInputFormatter.digitsOnly,
        LengthLimitingTextInputFormatter(6),
      ],
      textInputAction: onSubmitted == null ? TextInputAction.next : TextInputAction.done,
      validator: (value) =>
          RegExp(r'^\d{6}$').hasMatch(value ?? '') ? null : 'Introdu codul format din 6 cifre.',
      onFieldSubmitted: (_) => onSubmitted?.call(),
      decoration: const InputDecoration(labelText: 'Cod', border: OutlineInputBorder()),
    );
  }
}
