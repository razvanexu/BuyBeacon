import 'package:flutter/material.dart';

void showMessage(BuildContext context, String message) {
  showMessageOn(ScaffoldMessenger.of(context), message);
}

Future<void> showMessageOn(
  ScaffoldMessengerState messenger,
  String message, {
  SnackBarAction? action,
}) {
  messenger.hideCurrentSnackBar();
  return messenger
      .showSnackBar(
        SnackBar(
          content: Text(message),
          action: action,
          persist: false,
          duration: Duration(seconds: action == null ? 4 : 8),
        ),
      )
      .closed;
}

Future<void> openAndShowResult(BuildContext context, Widget screen) async {
  final message = await Navigator.push<String>(context, MaterialPageRoute(builder: (_) => screen));
  if (message != null && context.mounted) showMessage(context, message);
}
