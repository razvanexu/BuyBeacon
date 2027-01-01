import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/repositories/product_repository.dart';
import 'package:buy_beacon/repositories/shop_search_repository.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/services/geofence_service.dart';
import 'package:buy_beacon/services/guest_service.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/notification_channel_service.dart';
import 'package:buy_beacon/services/notification_decision_service.dart';
import 'package:buy_beacon/services/notification_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/theme/app_theme.dart';
import 'package:buy_beacon/utils/startup_step.dart';
import 'package:flutter/material.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:provider/provider.dart';

import 'screens/home_screen.dart';

final GlobalKey<NavigatorState> navigatorKey = GlobalKey<NavigatorState>();

void onNotificationTap(NotificationResponse response) {
  log(
    '[onNotificationTap] Notification tapped with payload: ${response.payload}',
    name: 'MyAppMain',
  );
  navigatorKey.currentState?.push(MaterialPageRoute(builder: (context) => const MapScreen()));
}

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  log('[main] App starting...', name: 'MyAppMain');
  final channelService = NotificationChannelService();

  final notificationService = NotificationService();

  final locationService = LocationService();

  final sessionService = SessionService();
  final sessionReady = sessionService.initialize();

  final guestService = GuestService();
  final guestReady = guestService.initialize();

  final settingsService = SettingsService();

  final productRepository = ProductRepository(
    sessionService: sessionService,
    guestService: guestService,
  );

  final productProvider = ProductProvider(
    productRepository: productRepository,
    sessionService: sessionService,
  );

  final geofenceService = GeofenceService(locationService: locationService);

  final notificationDecisionService = NotificationDecisionService(
    geofenceService: geofenceService,
    notificationService: notificationService,
    locationService: locationService,
    productRepository: productRepository,
    productProvider: productProvider,
    settingsService: settingsService,
  );

  final shoppingOrchestrator = ShoppingOrchestrator(
    productProvider: productProvider,
    productRepository: productRepository,
    geofenceService: geofenceService,
    locationService: locationService,
  );
  log('[main] ShoppingOrchestrator created.', name: 'MyAppMain');

  await runStartupStep(
    'settings',
    settingsService.initialize,
    timeout: const Duration(seconds: 10),
  );

  runApp(
    MultiProvider(
      providers: [
        Provider<ShoppingOrchestrator>(create: (_) => shoppingOrchestrator, lazy: false),
        Provider(create: (_) => ShopSearchRepository(sessionService, locationService)),
        ChangeNotifierProvider.value(value: locationService),
        ChangeNotifierProvider.value(value: productProvider),
        ChangeNotifierProvider.value(value: geofenceService),
        ChangeNotifierProvider.value(value: sessionService),
        ChangeNotifierProvider.value(value: guestService),
        ChangeNotifierProvider.value(value: settingsService),
      ],
      child: const BuyBeaconApp(),
    ),
  );

  notificationDecisionService.initialize();
  await runStartupStep(
    'geofences',
    geofenceService.initialize,
    timeout: const Duration(seconds: 5),
  );
  await runStartupStep('list', () async {
    await sessionReady;
    await guestReady;
    await productProvider.loadInitialData();
  });
  unawaited(runStartupStep('account list', productProvider.refresh));
  await runStartupStep(
    'notifications',
    () => notificationService.initialize(
      onNotificationTap: onNotificationTap,
      channels: channelService.notificationChannels,
    ),
  );
  await runStartupStep(
    'location',
    () => locationService.initialize(
      channel: NotificationChannelService.androidForegroundServiceChannel,
    ),
  );
}

class BuyBeaconApp extends StatelessWidget {
  const BuyBeaconApp({super.key});

  @override
  Widget build(BuildContext context) {
    log('[BuyBeaconApp] Build method called.', name: 'MyAppMain');
    context.watch<LocationService>();
    context.watch<GeofenceService>();

    return MaterialApp(
      navigatorKey: navigatorKey,
      title: 'BuyBeacon',
      theme: AppTheme.light,
      darkTheme: AppTheme.dark,
      themeMode: context.watch<SettingsService>().themeMode,
      home: const HomeScreen(),
    );
  }
}
