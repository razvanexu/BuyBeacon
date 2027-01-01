import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter_platform_interface/google_maps_flutter_platform_interface.dart';
import 'package:plugin_platform_interface/plugin_platform_interface.dart';

class FakeMaps extends Fake with MockPlatformInterfaceMixin implements GoogleMapsFlutterPlatform {
  final List<CameraUpdate> cameraMoves = [];
  String? style;

  @override
  Widget buildViewWithConfiguration(
    int creationId,
    PlatformViewCreatedCallback onPlatformViewCreated, {
    required MapWidgetConfiguration widgetConfiguration,
    MapConfiguration mapConfiguration = const MapConfiguration(),
    MapObjects mapObjects = const MapObjects(),
  }) => _FakeMapView(() {
    style = mapConfiguration.style;
    onPlatformViewCreated(creationId);
  });

  @override
  Future<void> updateMapConfiguration(MapConfiguration configuration, {required int mapId}) async {
    style = configuration.style ?? style;
  }

  @override
  Future<void> animateCamera(CameraUpdate cameraUpdate, {required int mapId}) async {
    cameraMoves.add(cameraUpdate);
  }

  @override
  Future<void> animateCameraWithConfiguration(
    CameraUpdate cameraUpdate,
    CameraUpdateAnimationConfiguration configuration, {
    required int mapId,
  }) => animateCamera(cameraUpdate, mapId: mapId);

  @override
  void dispose({required int mapId}) {}

  @override
  dynamic noSuchMethod(Invocation invocation) {
    final name = invocation.memberName.toString();
    return name.startsWith('Symbol("on') ? const Stream<Never>.empty() : Future<void>.value();
  }
}

class _FakeMapView extends StatefulWidget {
  final VoidCallback onCreated;

  const _FakeMapView(this.onCreated);

  @override
  State<_FakeMapView> createState() => _FakeMapViewState();
}

class _FakeMapViewState extends State<_FakeMapView> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => widget.onCreated());
  }

  @override
  Widget build(BuildContext context) => const ColoredBox(color: Colors.grey);
}
