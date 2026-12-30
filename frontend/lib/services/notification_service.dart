import 'dart:developer';
import 'dart:ui';

import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/services/notification_channel_service.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

class NotificationService {
  static final NotificationService _instance = NotificationService._internal();

  factory NotificationService() => _instance;

  NotificationService._internal();

  final FlutterLocalNotificationsPlugin _localNotificationsPlugin =
      FlutterLocalNotificationsPlugin();

  static const Duration _permissionTimeout = Duration(seconds: 30);

  static const AndroidNotificationChannel androidChannel =
      NotificationChannelService.androidReminderChannel;

  Future<void> initialize({
    void Function(NotificationResponse response)? onNotificationTap,
    required List<AndroidNotificationChannel> channels,
  }) async {
    final androidPlugin = _localNotificationsPlugin
        .resolvePlatformSpecificImplementation<AndroidFlutterLocalNotificationsPlugin>();

    for (final channel in channels) {
      await androidPlugin?.createNotificationChannel(channel);
    }

    log('Creating android notification channel...', name: 'NotificationService');
    await _localNotificationsPlugin
        .resolvePlatformSpecificImplementation<AndroidFlutterLocalNotificationsPlugin>()
        ?.createNotificationChannel(androidChannel);

    log('[NotificationService] Initializing...', name: 'NotificationService');
    final AndroidInitializationSettings initializationSettingsAndroid =
        AndroidInitializationSettings(CategoryStyle.other.notificationIcon);

    const DarwinInitializationSettings initializationSettingsIOS =
        DarwinInitializationSettings();

    final InitializationSettings initializationSettings = InitializationSettings(
      android: initializationSettingsAndroid,
      iOS: initializationSettingsIOS,
    );

    try {
      await _localNotificationsPlugin.initialize(
        settings: initializationSettings,
        onDidReceiveNotificationResponse:
            onNotificationTap ??
            (NotificationResponse response) async {
              log(
                'Notification tapped: ${response.payload}',
                name: 'NotificationService',
              );
            },
      );
      log(
        '[NotificationService] FlutterLocalNotificationsPlugin initialized successfully.',
        name: 'NotificationService',
      );
    } catch (e) {
      log(
        '[NotificationService] ERROR initializing FlutterLocalNotificationsPlugin: $e',
        name: 'NotificationService',
        error: e,
      );
    }
    log('NotificationService initialized.', name: 'NotificationService');

    final granted = await androidPlugin?.requestNotificationsPermission().timeout(
      _permissionTimeout,
    );
    log(
      '[NotificationService] POST_NOTIFICATIONS permission granted: $granted',
      name: 'NotificationService',
    );
  }

  Future<void> cancelNotification(int id) async {
    try {
      await _localNotificationsPlugin.cancel(id: id);
    } catch (e) {
      log('Could not cancel the notification.', name: 'NotificationService', error: e);
    }
  }

  Future<Set<int>?> activeReminderIds() async {
    try {
      final active = await _localNotificationsPlugin.getActiveNotifications();
      return {
        for (final notification in active)
          if (notification.channelId == androidChannel.id && notification.tag == null)
            ?notification.id,
      };
    } catch (e) {
      log('Could not read the notifications on screen.', name: 'NotificationService', error: e);
      return null;
    }
  }

  Future<void> showNotification({
    required int id,
    required String title,
    required String body,
    required Color color,
    required String icon,
    bool silent = false,
    String? payload,
  }) async {
    log(
      '[NotificationService] showNotification called. Id: $id, Silent: $silent, Title: "$title", Body: "$body", Payload: "$payload"',
      name: 'NotificationService',
    );
    final AndroidNotificationDetails androidDetails = AndroidNotificationDetails(
      androidChannel.id,
      androidChannel.name,
      channelDescription: androidChannel.description,
      importance: Importance.max,
      priority: Priority.high,
      playSound: true,
      silent: silent,
      color: color,
      icon: icon,
      ticker: 'BuyBeacon notification',
      autoCancel: true,
      showWhen: true,
    );
    final NotificationDetails notificationDetails = NotificationDetails(
      android: androidDetails,
    );

    try {
      await _localNotificationsPlugin.show(
        id: id,
        title: title,
        body: body,
        notificationDetails: notificationDetails,
        payload: payload,
      );
      log(
        '[NotificationService] Notification SHOWN successfully (or at least attempted). Title: "$title"',
        name: 'NotificationService',
      );
    } catch (e) {
      log(
        '[NotificationService] ERROR showing notification. Title: "$title", Error: $e',
        name: 'NotificationService',
        error: e,
      );
    }
    log('Showing notification $title', name: 'NotificationService');
  }
}
