import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/widgets/account_button.dart';
import 'package:buy_beacon/widgets/guest_limit_notice.dart';
import 'package:buy_beacon/widgets/guest_list_prompt.dart';
import 'package:buy_beacon/widgets/session_expired_banner.dart';
import 'package:buy_beacon/widgets/stop_app_button.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {
  //Controller to get the text from the input field
  final TextEditingController _textController = TextEditingController();

  final GlobalKey<ScaffoldMessengerState> _scaffoldMessengerKey =
      GlobalKey<ScaffoldMessengerState>();

  StreamSubscription? _orchestratorSubscription;
  LocationService? _locationService;

  // Dismissed for the current session only -- if the OEM health check still
  // reports the app isn't whitelisted next time the app is opened, the
  // banner reappears rather than being silenced forever.
  bool _powerManagerBannerDismissed = false;
  bool _isAdding = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_orchestratorSubscription == null) {
      final orchestrator = Provider.of<ShoppingOrchestrator>(context, listen: false);

      if (orchestrator.currentState.hasConnectionError) {
        _showConnectionErrorSnackbar();
      }

      _orchestratorSubscription = orchestrator.onStateChanged.listen(_handleStateChange);
      log('_handleStateChange called');
    }

    _locationService ??= Provider.of<LocationService>(context, listen: false)
      ..addListener(_handlePowerManagerPromptChanged);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // The user may have just come back from the OEM settings screen opened
    // via showPowerManager() -- re-check so the banner clears itself if
    // they whitelisted the app.
    if (state == AppLifecycleState.resumed) {
      _locationService?.startIfPermitted();
      _locationService?.refreshSettingsHealth();
      Provider.of<ProductProvider>(context, listen: false).refresh();
    }
  }

  void _handlePowerManagerPromptChanged() {
    if (!_locationService!.needsPowerManagerPrompt) {
      _powerManagerBannerDismissed = false;
    }
    if (mounted) setState(() {});
  }

  void _handleStateChange(ShoppingState state) {
    log('--- _handleStateChange ---');
    log('Received state: hasConnectionError = ${state.hasConnectionError}');
    if (state.hasConnectionError) {
      log(
        'Condition state.hasConnectionError is TRUE. Calling _showConnectionErrorSnackbar...',
      );
      _showConnectionErrorSnackbar();
      log('Condition state.hasConnectionError is FALSE.');
    }
  }

  void _showConnectionErrorSnackbar() {
    log('_showConnectionErrorSnackbar called');
    _scaffoldMessengerKey.currentState?.removeCurrentSnackBar();
    _scaffoldMessengerKey.currentState?.showSnackBar(
      const SnackBar(
        content: Text('Magazinele nu au putut fi actualizate. Verifică internetul.'),
        duration: Duration(seconds: 5),
      ),
    );
  }

  @override
  void dispose() {
    _locationService?.removeListener(_handlePowerManagerPromptChanged);
    WidgetsBinding.instance.removeObserver(this);
    _orchestratorSubscription?.cancel();
    _textController.dispose();
    super.dispose();
  }

  //UI Builder methods
  @override
  Widget build(BuildContext context) {
    final orchestrator = Provider.of<ShoppingOrchestrator>(context, listen: false);

    return ScaffoldMessenger(
      key: _scaffoldMessengerKey,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('BuyBeacon'),
          actions: [
            IconButton(
              icon: const Icon(Icons.map),
              onPressed: () {
                Navigator.push(
                  context,
                  MaterialPageRoute(builder: (context) => const MapScreen()),
                );
              },
            ),
            const AccountButton(),
            const StopAppButton(),
          ],
          //progress indicator
          bottom: PreferredSize(
            preferredSize: const Size.fromHeight(4.0),
            child: StreamBuilder<ShoppingState>(
              stream: orchestrator.onStateChanged,
              initialData: orchestrator.currentState,
              builder: (context, snapshot) {
                final isLoading = snapshot.data?.isLoading ?? false;
                return isLoading
                    ? const LinearProgressIndicator()
                    : const SizedBox.shrink();
              },
            ),
          ),
        ),
        body: Column(
          children: [
            const GuestListPrompt(),
            const SessionExpiredBanner(),
            if (_locationService?.needsPowerManagerPrompt == true &&
                !_powerManagerBannerDismissed)
              _buildPowerManagerBanner(),
            _buildProductInput(),
            const GuestLimitNotice(),
            _buildProductList(),
          ],
        ),
      ),
    );
  }

  Widget _buildPowerManagerBanner() {
    return MaterialBanner(
      content: const Text(
        'Telefonul poate opri BuyBeacon în fundal și nu mai primești notificări. '
        'Setările de baterie nu sunt mereu de ajuns: activează și pornirea automată '
        'și blochează aplicația în lista de aplicații recente.',
      ),
      leading: const Icon(Icons.battery_alert),
      actions: [
        TextButton(
          onPressed: () {
            setState(() => _powerManagerBannerDismissed = true);
          },
          child: const Text('Închide'),
        ),
        TextButton(
          onPressed: () => _locationService?.openPowerManager(),
          child: const Text('Deschide setările'),
        ),
      ],
    );
  }

  //input field and the "Add button
  Widget _buildProductInput() {
    return Padding(
      padding: const EdgeInsets.all(16.0),
      child: Row(
        children: [
          Expanded(
            child: TextField(
              controller: _textController,
              decoration: const InputDecoration(
                labelText: 'Adaugă un produs',
                border: OutlineInputBorder(),
              ),
              onSubmitted: (value) {
                _addProduct();
              },
            ),
          ),
          const SizedBox(width: 16.0),
          ElevatedButton(
            onPressed: _isAdding ? null : _addProduct,
            style: ElevatedButton.styleFrom(
              padding: const EdgeInsets.symmetric(vertical: 16.0),
            ),
            child: const Icon(Icons.add),
          ),
        ],
      ),
    );
  }

  Widget _buildProductList() {
    // The Consumer widget listens for changes in ProductProvider
    // and rebuilds the ListView whenever notifyListeners() is called.
    return Consumer<ProductProvider>(
      builder: (context, provider, child) {
        if (!provider.isInitialized) {
          return const Expanded(child: Center(child: CircularProgressIndicator()));
        } else if (provider.products.isEmpty) {
          return const Expanded(
            child: Center(child: Text('Lista ta de cumpărături este goală.')),
          );
        }
        return Expanded(
          child: ListView.builder(
            itemCount: provider.products.length,
            itemBuilder: (context, index) {
              final product = provider.products[index];
              return ListTile(
                title: Text(product.name),
                trailing: IconButton(
                  icon: const Icon(Icons.delete_outline, color: Colors.red),
                  tooltip: 'Șterge',
                  onPressed: () => _deleteProduct(product.id!),
                ),
              );
            },
          ),
        );
      },
    );
  }

  void _showMessage(String message, {SnackBarAction? action}) {
    final messenger = _scaffoldMessengerKey.currentState;
    if (messenger != null) showMessageOn(messenger, message, action: action);
  }

  Future<void> _openLogin() async {
    final message = await Navigator.push<String>(
      context,
      MaterialPageRoute(builder: (_) => const LoginScreen()),
    );
    if (message != null) _showMessage(message);
  }

  Future<void> _deleteProduct(int id) async {
    try {
      await context.read<ProductProvider>().deleteProduct(id);
      _showMessage('Produsul a fost șters.');
    } catch (e, s) {
      log('Could not delete the product.', name: 'HomeScreen', error: e, stackTrace: s);
      _showMessage(errorMessage(e));
    }
  }

  Future<void> _addProduct() async {
    if (_isAdding) return;
    setState(() => _isAdding = true);
    final name = _textController.text;
    try {
      if (!await _saveProduct(name)) return;
      if (mounted && _textController.text == name) _textController.clear();
      _showMessage('Produsul a fost adăugat.');
    } catch (e, s) {
      log('Could not add the product.', name: 'HomeScreen', error: e, stackTrace: s);
      _showMessage(
        errorMessage(e),
        action: e is GuestLimitException
            ? SnackBarAction(label: 'Conectare', onPressed: _openLogin)
            : null,
      );
    } finally {
      if (mounted) setState(() => _isAdding = false);
    }
  }

  Future<bool> _saveProduct(String name) async {
    final provider = context.read<ProductProvider>();
    if (await provider.lookupCategory(name) != null) {
      await provider.addProduct(name);
      return true;
    }
    final options = await provider.getCategoryOptions();
    if (!mounted) return false;
    final selected = await _showCategoryPicker(context, options);
    if (selected == null) return false;
    await provider.addProductWithCategory(name, selected.code);
    return true;
  }

  Future<CategoryOption?> _showCategoryPicker(
    BuildContext context,
    List<CategoryOption> options,
  ) {
    return showDialog<CategoryOption>(
      context: context,
      builder: (dialogContext) {
        return SimpleDialog(
          title: const Text('Ce fel de magazin vinde acest produs?'),
          children: options
              .map(
                (option) => SimpleDialogOption(
                  onPressed: () => Navigator.pop(dialogContext, option),
                  child: Text(option.label),
                ),
              )
              .toList(),
        );
      },
    );
  }
}
