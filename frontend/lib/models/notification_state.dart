import 'package:buy_beacon/models/reminder.dart';

class NotificationState {
  final Set<String> knownAnnouncements;
  final Map<String, DateTime> lastAlerts;
  final List<Reminder> reminders;

  const NotificationState({
    this.knownAnnouncements = const {},
    this.lastAlerts = const {},
    this.reminders = const [],
  });

  Map<String, dynamic> toJson() => {
    'known': knownAnnouncements.toList(),
    'alerts': lastAlerts.map((group, time) => MapEntry(group, time.toIso8601String())),
    'reminders': [for (final reminder in reminders) reminder.toJson()],
  };

  factory NotificationState.fromJson(Object? json) {
    if (json is! Map<String, dynamic>) {
      return NotificationState(knownAnnouncements: (json as List<dynamic>).cast<String>().toSet());
    }
    return NotificationState(
      knownAnnouncements: (json['known'] as List<dynamic>).cast<String>().toSet(),
      lastAlerts: (json['alerts'] as Map<String, dynamic>).map(
        (group, time) => MapEntry(group, DateTime.parse(time as String)),
      ),
      reminders: [
        for (final reminder in (json['reminders'] as List<dynamic>).cast<Map<String, dynamic>>())
          Reminder.fromJson(reminder),
      ],
    );
  }
}
