class Session {
  final String token;
  final String email;
  final DateTime expiresAt;

  const Session({required this.token, required this.email, required this.expiresAt});

  factory Session.fromMap(Map<String, dynamic> map) {
    return Session(
      token: map['token'] as String,
      email: map['email'] as String,
      expiresAt: DateTime.parse(map['expiresAt'] as String),
    );
  }

  Map<String, dynamic> toMap() {
    return {'token': token, 'email': email, 'expiresAt': expiresAt.toIso8601String()};
  }
}
