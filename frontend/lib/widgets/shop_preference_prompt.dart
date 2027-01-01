import 'package:buy_beacon/models/shop_preference.dart';
import 'package:buy_beacon/services/settings_service.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class ShopPreferencePrompt extends StatefulWidget {
  const ShopPreferencePrompt({super.key});

  @override
  State<ShopPreferencePrompt> createState() => _ShopPreferencePromptState();
}

class _ShopPreferencePromptState extends State<ShopPreferencePrompt> {
  bool _isAsking = false;

  @override
  Widget build(BuildContext context) {
    final mustAsk = context.watch<SettingsService>().mustAskShopPreference;
    final isVisible = ModalRoute.isCurrentOf(context) ?? false;
    if (mustAsk && isVisible && !_isAsking) {
      _isAsking = true;
      WidgetsBinding.instance.addPostFrameCallback((_) => _ask());
    }
    return const SizedBox.shrink();
  }

  Future<void> _ask() async {
    if (!mounted) return;
    final settings = context.read<SettingsService>();
    if (settings.mustAskShopPreference && ModalRoute.of(context)?.isCurrent == true) {
      final preference = await showDialog<ShopPreference>(
        context: context,
        builder: (dialogContext) => SimpleDialog(
          title: const Text(ShopPreference.question),
          children: [
            for (final preference in ShopPreference.values)
              ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: 24),
                leading: Icon(
                  preference == ShopPreference.closest ? Icons.near_me : Icons.inventory_2_outlined,
                ),
                title: Text(preference.label),
                subtitle: Text(preference.description),
                onTap: () => Navigator.pop(dialogContext, preference),
              ),
          ],
        ),
      );
      await settings.chooseShopPreference(preference ?? ShopPreference.closest);
    }
    if (mounted) setState(() => _isAsking = false);
  }
}
