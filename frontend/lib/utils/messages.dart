import 'package:flutter/material.dart';

void showMessage(BuildContext context, String message) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(message)));
}

Future<void> openAndShowResult(BuildContext context, Widget screen) async {
  final message = await Navigator.push<String>(
    context,
    MaterialPageRoute(builder: (_) => screen),
  );
  if (message != null && context.mounted) showMessage(context, message);
}
