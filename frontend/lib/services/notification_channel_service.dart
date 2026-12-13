import 'package:flutter_local_notifications/flutter_local_notifications.dart';

class NotificationChannelService {
  static const AndroidNotificationChannel androidReminderChannel =
      AndroidNotificationChannel(
        'buybeacon_reminders_channel_id',
        'Magazine din apropiere',
        description: 'Notificări când ajungi lângă un magazin potrivit pentru lista ta',
        importance: Importance.max,
        playSound: true,
      );

  static const AndroidNotificationChannel
  androidForegroundServiceChannel = AndroidNotificationChannel(
    'buybeacon_service_channel_id',
    'Rulare în fundal',
    description:
        'Notificare permanentă cerută de Android cât timp aplicația urmărește poziția.',
    importance: Importance.low,
    playSound: false,
  );

  List<AndroidNotificationChannel> get notificationChannels => [
    androidReminderChannel,
    androidForegroundServiceChannel,
  ];
}
