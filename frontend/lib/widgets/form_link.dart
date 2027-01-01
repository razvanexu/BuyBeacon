import 'package:flutter/material.dart';

class FormLink extends StatelessWidget {
  final String text;
  final VoidCallback? onPressed;

  const FormLink(this.text, {super.key, required this.onPressed});

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: Alignment.centerLeft,
      child: TextButton(
        style: TextButton.styleFrom(padding: EdgeInsets.zero, alignment: Alignment.centerLeft),
        onPressed: onPressed,
        child: Text(text),
      ),
    );
  }
}
