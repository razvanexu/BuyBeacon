import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = context.watch<SettingsService>();
    return Scaffold(
      appBar: AppBar(title: const Text('Setări')),
      body: RadioGroup<ShopPreference>(
        groupValue: settings.shopPreference,
        onChanged: (preference) {
          if (preference != null) settings.chooseShopPreference(preference);
        },
        child: ListView(
          children: [
            ListTile(
              title: Text(
                ShopPreference.question,
                style: Theme.of(context).textTheme.titleMedium,
              ),
            ),
            for (final preference in ShopPreference.values)
              RadioListTile<ShopPreference>(
                value: preference,
                title: Text(preference.label),
              ),
          ],
        ),
      ),
    );
  }
}
