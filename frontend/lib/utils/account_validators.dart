final RegExp _emailPattern = RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$');
const int _minPasswordLength = 8;

String? validateEmail(String? value) {
  final email = value?.trim() ?? '';
  if (email.isEmpty) return 'Scrie adresa de email.';
  return _emailPattern.hasMatch(email) ? null : 'Adresa de email nu este validă.';
}

String? validateRequiredPassword(String? value) {
  return value == null || value.isEmpty ? 'Scrie parola.' : null;
}

const String newPasswordHint = 'Cel puțin $_minPasswordLength caractere.';

String? validateNewPassword(String? value) {
  final password = value ?? '';
  if (password.trim().isEmpty || password.length < _minPasswordLength) {
    return 'Parola trebuie să aibă cel puțin $_minPasswordLength caractere.';
  }
  return null;
}

String? validateRepeatedPassword(String? value, String password) {
  return value == password ? null : 'Parolele nu sunt la fel.';
}
