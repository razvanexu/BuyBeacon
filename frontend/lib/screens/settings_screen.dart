import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:buy_beacon/widgets/choice_tile.dart';
import 'package:buy_beacon/widgets/section_title.dart';
import 'package:buy_beacon/widgets/segment_label.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  @override
  void initState() {
    super.initState();
    context.read<LocationService>().refreshSettingsHealth();
  }

  @override
  Widget build(BuildContext context) {
    final settings = context.watch<SettingsService>();
    final location = context.watch<LocationService>();
    final theme = Theme.of(context);
    return Scaffold(
      appBar: AppBar(title: const Text('Setări')),
      body: ListView(
        padding: const EdgeInsets.symmetric(vertical: 8),
        children: [
          const SectionTitle(ShopPreference.question),
          for (final preference in ShopPreference.values)
            ChoiceTile(
              leading: Icon(
                preference == settings.shopPreference
                    ? Icons.radio_button_checked
                    : Icons.radio_button_off,
              ),
              title: preference.label,
              subtitle: Text(preference.description),
              isSelected: preference == settings.shopPreference,
              onTap: () => settings.chooseShopPreference(preference),
            ),
          const SectionTitle('Aspect'),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
            child: SegmentedButton<ThemeMode>(
              showSelectedIcon: false,
              segments: const [
                ButtonSegment(value: ThemeMode.system, label: SegmentLabel('Ca telefonul')),
                ButtonSegment(value: ThemeMode.light, label: SegmentLabel('Luminos')),
                ButtonSegment(value: ThemeMode.dark, label: SegmentLabel('Întunecat')),
              ],
              selected: {settings.themeMode},
              onSelectionChanged: (selected) => settings.chooseThemeMode(selected.single),
            ),
          ),
          const SectionTitle('Baterie și fundal'),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: Text(
              'Ca să primești notificări cu ecranul stins, telefonul trebuie să lase BuyBeacon '
              'să ruleze în fundal.',
              style: theme.textTheme.bodyMedium!.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
          _buildBatteryTile(location),
          if (location.needsPowerManagerPrompt) ...[
            ChoiceTile(
              leading: const Icon(Icons.power_settings_new),
              title: 'Pornire automată',
              subtitle: const Text('Activează BuyBeacon în lista telefonului.'),
              trailing: const _OpenIcon(),
              onTap: location.openPowerManager,
            ),
            const ChoiceTile(
              leading: Icon(Icons.lock_outline),
              title: 'Aplicații recente',
              subtitle: Text('Blochează BuyBeacon în listă, cu lacătul.'),
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildBatteryTile(LocationService location) {
    if (location.hasBatteryLimits == false) {
      return ChoiceTile(
        leading: Icon(Icons.check_circle, color: Theme.of(context).colorScheme.onSurface),
        title: 'Baterie fără restricții',
        subtitle: const Text('BuyBeacon poate rula în fundal.'),
      );
    }
    return ChoiceTile(
      leading: const Icon(Icons.battery_alert),
      title: 'Restricții de baterie',
      subtitle: const Text('Scoate restricțiile pentru BuyBeacon.'),
      trailing: const _OpenIcon(),
      onTap: location.openBatterySettings,
    );
  }
}

class _OpenIcon extends StatelessWidget {
  const _OpenIcon();

  @override
  Widget build(BuildContext context) =>
      const Padding(padding: EdgeInsets.only(right: 8), child: Icon(Icons.chevron_right));
}
