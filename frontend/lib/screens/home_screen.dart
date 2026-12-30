import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/shop_location.dart';
import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/category_picker_screen.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/screens/settings_screen.dart';
import 'package:buy_beacon/screens/target_shop_screen.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/utils/stock_texts.dart';
import 'package:buy_beacon/utils/store_groups.dart';
import 'package:buy_beacon/widgets/account_button.dart';
import 'package:buy_beacon/widgets/add_product_dialog.dart';
import 'package:buy_beacon/widgets/guest_limit_notice.dart';
import 'package:buy_beacon/widgets/guest_list_prompt.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:buy_beacon/widgets/session_expired_banner.dart';
import 'package:buy_beacon/widgets/shop_preference_prompt.dart';
import 'package:buy_beacon/widgets/stop_app_button.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';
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

  Set<int> _selectedIds = {};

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
      _refreshAfterResume();
    }
  }

  bool get _isInFront => ModalRoute.of(context)?.isCurrent ?? true;

  Future<void> _refreshAfterResume() async {
    final orchestrator = context.read<ShoppingOrchestrator>();
    await context.read<ProductProvider>().refresh();
    final refreshed = await orchestrator.refreshStock(onlyIfOld: true);
    if (refreshed != StockRefresh.failed || !mounted) return;
    if (_isInFront) {
      _showMessage(stockNotRefreshedMessage);
    } else {
      showMessage(context, stockNotRefreshedMessage);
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
    if (state.hasConnectionError && _isInFront) {
      log('Condition state.hasConnectionError is TRUE. Calling _showConnectionErrorSnackbar...');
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
    final selected = context
        .watch<ProductProvider>()
        .products
        .where((product) => _selectedIds.contains(product.id))
        .toList();
    final isSelecting = selected.isNotEmpty;

    final screen = ScaffoldMessenger(
      key: _scaffoldMessengerKey,
      child: Scaffold(
        appBar: AppBar(
          titleSpacing: isSelecting ? null : 8,
          leading: isSelecting
              ? IconButton(
                  icon: const Icon(Icons.close),
                  tooltip: 'Renunță',
                  onPressed: _clearSelection,
                )
              : null,
          title: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(isSelecting ? 'Selectate: ${selected.length}' : 'BuyBeacon'),
          ),
          actions: isSelecting
              ? [
                  IconButton(
                    icon: const Icon(Icons.drive_file_move_outline),
                    tooltip: 'Mută la un magazin',
                    onPressed: () => _chooseStore(selected),
                  ),
                ]
              : [
                  const RefreshStockButton(),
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
                  IconButton(
                    icon: const Icon(Icons.settings_outlined),
                    tooltip: 'Setări',
                    onPressed: () {
                      Navigator.push(
                        context,
                        MaterialPageRoute(builder: (_) => const SettingsScreen()),
                      );
                    },
                  ),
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
                return isLoading ? const LinearProgressIndicator() : const SizedBox.shrink();
              },
            ),
          ),
        ),
        body: Column(
          children: [
            const ShopPreferencePrompt(),
            const GuestListPrompt(),
            const SessionExpiredBanner(),
            if (_locationService?.needsPowerManagerPrompt == true && !_powerManagerBannerDismissed)
              _buildPowerManagerBanner(),
            _buildProductInput(),
            const GuestLimitNotice(),
            _buildProductList(),
          ],
        ),
      ),
    );
    return PopScope(
      canPop: !isSelecting,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _clearSelection();
      },
      child: screen,
    );
  }

  void _clearSelection() => setState(() => _selectedIds = {});

  void _toggleSelection(Product product) {
    final id = product.id!;
    setState(() {
      _selectedIds = _selectedIds.contains(id)
          ? _selectedIds.difference({id})
          : {..._selectedIds, id};
    });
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
          if (context.watch<SessionService>().isLoggedIn)
            IconButton(
              icon: const Icon(Icons.add_business_outlined),
              tooltip: 'Adaugă la un magazin',
              onPressed: _isAdding ? null : _addToChosenStore,
            )
          else
            const SizedBox(width: 16.0),
          ElevatedButton(
            onPressed: _isAdding ? null : () => _addProduct(),
            style: ElevatedButton.styleFrom(padding: const EdgeInsets.symmetric(vertical: 16.0)),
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
          return const Expanded(child: Center(child: Text('Lista ta de cumpărături este goală.')));
        }
        final orchestrator = context.read<ShoppingOrchestrator>();
        return Expanded(
          child: StreamBuilder<ShoppingState>(
            stream: orchestrator.onStateChanged,
            initialData: orchestrator.currentState,
            builder: (context, snapshot) {
              final shops = snapshot.data?.shopLocations ?? const <ShopLocation>[];
              final location = _locationService?.userLocation;
              final position = location == null
                  ? null
                  : LatLng(location.latitude, location.longitude);
              final groups = groupByStore(provider.products);
              final isSelecting = provider.products.any(
                (product) => _selectedIds.contains(product.id),
              );
              final hasStores = groups.keys.any((store) => !store.isAnywhere);
              return ListView(
                children: [
                  for (final MapEntry(key: store, value: products) in groups.entries) ...[
                    if (hasStores) _buildStoreHeader(store),
                    for (final product in products)
                      _buildProduct(
                        product,
                        isSelecting: isSelecting,
                        categoryId: snapshot.data?.productCategories[product.name]?.id,
                        stock: stockInList(product, shops, position),
                        needsCategory:
                            store.isAnywhere &&
                            (snapshot.data?.needsCategory(product.name) ?? false),
                      ),
                  ],
                ],
              );
            },
          ),
        );
      },
    );
  }

  Widget _buildStoreHeader(StoreChoice store) {
    final theme = Theme.of(context);
    return ListTile(
      key: ValueKey(store),
      tileColor: theme.colorScheme.surfaceContainerHighest,
      leading: Icon(store.isAnywhere ? Icons.location_on_outlined : Icons.storefront),
      title: Text(store.label, style: theme.textTheme.titleMedium),
      trailing: store.isChain
          ? null
          : IconButton(
              icon: const Icon(Icons.add),
              tooltip: 'Adaugă la ${store.label}',
              onPressed: () => _addToStore(store),
            ),
    );
  }

  Widget _buildProduct(
    Product product, {
    required bool isSelecting,
    required bool needsCategory,
    required String? categoryId,
    required String? stock,
  }) {
    final isSelected = _selectedIds.contains(product.id);
    return ListTile(
      leading: isSelecting
          ? Icon(isSelected ? Icons.check_box : Icons.check_box_outline_blank)
          : null,
      selected: isSelected,
      title: Text(product.name),
      subtitle: needsCategory
          ? Text(
              'Alege categoria ca să căutăm magazine',
              style: TextStyle(color: Theme.of(context).colorScheme.primary),
            )
          : stock == null
          ? null
          : Text(stock),
      onTap: isSelecting
          ? () => _toggleSelection(product)
          : needsCategory
          ? () => _chooseCategory(product.name)
          : null,
      onLongPress: () {
        if (_requireAccount()) _toggleSelection(product);
      },
      trailing: isSelecting
          ? null
          : Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (!needsCategory && context.watch<SessionService>().isLoggedIn)
                  IconButton(
                    icon: const Icon(Icons.category_outlined),
                    tooltip: 'Schimbă categoria',
                    onPressed: () => _chooseCategory(product.name, categoryId: categoryId),
                  ),
                if (!needsCategory)
                  IconButton(
                    icon: const Icon(Icons.storefront_outlined),
                    tooltip: 'Alege magazinul',
                    onPressed: () => _chooseStore([product]),
                  ),
                IconButton(
                  icon: const Icon(Icons.delete_outline, color: Colors.red),
                  tooltip: 'Șterge',
                  onPressed: () => _deleteProduct(product.id!),
                ),
              ],
            ),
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

  Future<void> _addProduct([StoreChoice store = const StoreChoice.anywhere()]) async {
    if (_isAdding) return;
    setState(() => _isAdding = true);
    final name = _textController.text;
    try {
      if (!await _saveProduct(name, store)) return;
      if (mounted && _textController.text == name) _textController.clear();
      _showMessage('Produsul a fost adăugat.');
    } catch (e, s) {
      log('Could not add the product.', name: 'HomeScreen', error: e, stackTrace: s);
      if (e is ProductAddedWithoutStoreException && mounted && _textController.text == name) {
        _textController.clear();
      }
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

  Future<void> _addToChosenStore() async {
    final store = await Navigator.push<StoreChoice>(
      context,
      MaterialPageRoute(builder: (_) => const TargetShopScreen()),
    );
    if (store == null || !mounted) return;
    if (_textController.text.trim().isEmpty) {
      await _addToStore(store);
    } else {
      await _addProduct(store);
    }
  }

  Future<void> _addToStore(StoreChoice store) {
    return showDialog<void>(
      context: context,
      builder: (_) => AddProductDialog(
        store: store.label,
        onAdd: (name) async {
          try {
            if (!await _saveProduct(name, store)) return false;
            _showMessage('Produsul a fost adăugat.');
          } on ProductAddedWithoutStoreException catch (e) {
            _showMessage(errorMessage(e));
          }
          return true;
        },
      ),
    );
  }

  Future<bool> _saveProduct(String name, StoreChoice store) async {
    final provider = context.read<ProductProvider>();
    final category = await provider.lookupCategory(name);
    if (category.isChosen) {
      await provider.addProduct(name, store: store);
      return true;
    }
    if (!mounted) return false;
    final selected = await _pickCategory(name);
    if (selected == null) return false;
    await provider.addProductWithCategory(name, selected.id, store: store);
    return true;
  }

  Future<void> _chooseCategory(String name, {String? categoryId}) async {
    final provider = context.read<ProductProvider>();
    final selected = await _pickCategory(name, categoryId: categoryId);
    if (selected == null) return;
    try {
      await provider.chooseCategory(name, selected.id);
      _showMessage('Categoria a fost salvată.');
    } catch (e, s) {
      log('Could not save the category.', name: 'HomeScreen', error: e, stackTrace: s);
      _showMessage(errorMessage(e));
    }
  }

  bool _requireAccount() {
    if (context.read<SessionService>().isLoggedIn) return true;
    _showMessage(
      'Conectează-te ca să alegi un magazin pentru un produs.',
      action: SnackBarAction(label: 'Conectare', onPressed: _openLogin),
    );
    return false;
  }

  Future<void> _chooseStore(List<Product> products) async {
    if (!_requireAccount()) return;
    final provider = context.read<ProductProvider>();
    final store = await Navigator.push<StoreChoice>(
      context,
      MaterialPageRoute(builder: (_) => TargetShopScreen(products: products)),
    );
    if (store == null) return;
    if (mounted) _clearSelection();
    try {
      await provider.moveProducts(products, store);
      _showMessage(
        store.isAnywhere ? 'Căutăm din nou în toate magazinele.' : 'Magazinul a fost ales.',
      );
    } catch (e, s) {
      log('Could not save the chosen shop.', name: 'HomeScreen', error: e, stackTrace: s);
      _showMessage(errorMessage(e));
    }
  }

  Future<CategoryOption?> _pickCategory(String productName, {String? categoryId}) {
    return Navigator.push<CategoryOption>(
      context,
      MaterialPageRoute(
        builder: (_) =>
            CategoryPickerScreen(productName: productName, selectedCategoryId: categoryId),
      ),
    );
  }
}
