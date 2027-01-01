import 'dart:async';
import 'dart:developer';

import 'package:buy_beacon/models/category_option.dart';
import 'package:buy_beacon/models/category_style.dart';
import 'package:buy_beacon/models/product.dart';
import 'package:buy_beacon/models/stock_refresh.dart';
import 'package:buy_beacon/models/store_choice.dart';
import 'package:buy_beacon/models/target_shop.dart';
import 'package:buy_beacon/orchestrators/shopping_orchestrator.dart';
import 'package:buy_beacon/orchestrators/shopping_state.dart';
import 'package:buy_beacon/providers/product_provider.dart';
import 'package:buy_beacon/screens/category_picker_screen.dart';
import 'package:buy_beacon/screens/login_screen.dart';
import 'package:buy_beacon/screens/map_screen.dart';
import 'package:buy_beacon/screens/target_shop_screen.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/location_service.dart';
import 'package:buy_beacon/services/session_service.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';
import 'package:buy_beacon/theme/app_colors.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/location_utils.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/utils/product_count.dart';
import 'package:buy_beacon/utils/product_status.dart';
import 'package:buy_beacon/utils/store_groups.dart';
import 'package:buy_beacon/widgets/add_product_dialog.dart';
import 'package:buy_beacon/widgets/app_logo.dart';
import 'package:buy_beacon/widgets/app_menu.dart';
import 'package:buy_beacon/widgets/empty_list_card.dart';
import 'package:buy_beacon/widgets/guest_limit_notice.dart';
import 'package:buy_beacon/widgets/guest_list_prompt.dart';
import 'package:buy_beacon/widgets/product_tile.dart';
import 'package:buy_beacon/widgets/refresh_stock_button.dart';
import 'package:buy_beacon/widgets/session_expired_banner.dart';
import 'package:buy_beacon/widgets/shop_preference_prompt.dart';
import 'package:buy_beacon/widgets/store_header.dart';
import 'package:buy_beacon/widgets/titled_menu.dart';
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
  final FocusNode _productFocus = FocusNode();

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
    _productFocus.dispose();
    super.dispose();
  }

  //UI Builder methods
  @override
  Widget build(BuildContext context) {
    final orchestrator = Provider.of<ShoppingOrchestrator>(context, listen: false);
    final provider = context.watch<ProductProvider>();
    final selected = provider.products
        .where((product) => _selectedIds.contains(product.id))
        .toList();
    final isSelecting = selected.isNotEmpty;

    final screen = ScaffoldMessenger(
      key: _scaffoldMessengerKey,
      child: StreamBuilder<ShoppingState>(
        stream: orchestrator.onStateChanged,
        initialData: orchestrator.currentState,
        builder: (context, snapshot) {
          final state = snapshot.data ?? ShoppingState();
          return Scaffold(
            appBar: isSelecting ? _buildSelectionBar(selected.length) : _buildAppBar(state),
            bottomNavigationBar: isSelecting ? _buildMoveButton(selected) : null,
            body: Column(
              children: [
                const ShopPreferencePrompt(),
                const GuestListPrompt(),
                Expanded(
                  child: CustomScrollView(
                    slivers: [
                      if (isSelecting)
                        SliverToBoxAdapter(child: _buildSelectionHint())
                      else ...[
                        SliverToBoxAdapter(child: _buildTop()),
                        PinnedHeaderSliver(child: _buildProductInput()),
                        SliverToBoxAdapter(child: _buildListInfo(provider)),
                      ],
                      if (!provider.isInitialized)
                        const SliverFillRemaining(
                          hasScrollBody: false,
                          child: Center(child: CircularProgressIndicator()),
                        )
                      else if (provider.products.isEmpty)
                        SliverToBoxAdapter(child: EmptyListCard(onAdd: _productFocus.requestFocus))
                      else
                        SliverList.list(children: _buildProductList(provider.products, state)),
                      const SliverToBoxAdapter(child: SizedBox(height: 16)),
                    ],
                  ),
                ),
              ],
            ),
          );
        },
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

  AppBar _buildAppBar(ShoppingState state) {
    return AppBar(
      titleSpacing: 16,
      title: const FittedBox(fit: BoxFit.scaleDown, child: AppLogo()),
      actions: [
        TextButton(
          style: TextButton.styleFrom(
            foregroundColor: Theme.of(context).appBarTheme.foregroundColor,
          ),
          onPressed: () {
            Navigator.push(context, MaterialPageRoute(builder: (_) => const MapScreen()));
          },
          child: const Text('Hartă'),
        ),
        const AppMenu(),
      ],
      bottom: PreferredSize(
        preferredSize: const Size.fromHeight(4.0),
        child: state.isLoading ? const LinearProgressIndicator() : const SizedBox.shrink(),
      ),
    );
  }

  AppBar _buildSelectionBar(int count) {
    return AppBar(
      leading: IconButton(
        icon: const Icon(Icons.close),
        tooltip: 'Renunță',
        onPressed: _clearSelection,
      ),
      title: Text(count == 1 ? 'Un produs selectat' : '${productCount(count)} selectate'),
      bottom: const PreferredSize(preferredSize: Size.fromHeight(4.0), child: SizedBox.shrink()),
    );
  }

  Widget _buildSelectionHint() {
    return Padding(
      padding: const EdgeInsets.all(16),
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: AppColors.blueSoft,
          borderRadius: BorderRadius.circular(8),
        ),
        child: const Padding(
          padding: EdgeInsets.all(12),
          child: Text('Atinge produsele pe care vrei să le muți.'),
        ),
      ),
    );
  }

  Widget _buildMoveButton(List<Product> selected) {
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: FilledButton(
          onPressed: () => _chooseStore(selected),
          child: const Text('Mută la un magazin'),
        ),
      ),
    );
  }

  Widget _buildTop() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const SessionExpiredBanner(),
        if (_locationService?.needsPowerManagerPrompt == true && !_powerManagerBannerDismissed)
          _buildPowerManagerBanner(),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
          child: Text('Lista de cumpărături', style: Theme.of(context).textTheme.headlineSmall),
        ),
      ],
    );
  }

  Widget _buildListInfo(ProductProvider provider) {
    final theme = Theme.of(context);
    final count = provider.products.length;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const GuestLimitNotice(),
        if (provider.isInitialized && count > 0)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
            child: Text(
              [
                count == 1 ? '1 produs' : productCount(count),
                if (_locationService?.isTracking == true) 'Monitorizare activă',
              ].join(' · '),
              style: theme.textTheme.bodyMedium!.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
      ],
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
    return Material(
      color: Theme.of(context).scaffoldBackgroundColor,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
        child: Row(
          children: [
            Expanded(
              child: TextField(
                controller: _textController,
                focusNode: _productFocus,
                decoration: const InputDecoration(hintText: 'Adaugă un produs…'),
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
              const SizedBox(width: 8),
            Tooltip(
              message: 'Adaugă produsul',
              child: FilledButton(
                onPressed: _isAdding ? null : () => _addProduct(),
                child: const Icon(Icons.add),
              ),
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _buildProductList(List<Product> products, ShoppingState state) {
    final location = _locationService?.userLocation;
    final position = location == null ? null : LatLng(location.latitude, location.longitude);
    final groups = groupByStore(products);
    final isSelecting = products.any((product) => _selectedIds.contains(product.id));
    final hasStores = groups.keys.any((store) => !store.isAnywhere);
    return [
      for (final MapEntry(key: store, value: products) in groups.entries) ...[
        if (hasStores)
          StoreHeader(
            key: ValueKey(store),
            store: store,
            distance: _distanceTo(products.first.targetShop, position),
            onAdd: isSelecting || store.isAnywhere || store.isChain
                ? null
                : () => _addToStore(store),
          ),
        for (final product in products)
          _buildProduct(
            product,
            isSelecting: isSelecting,
            categoryId: state.productCategories[product.name]?.id,
            status: productStatus(product, state.shopLocations, position),
            needsCategory: store.isAnywhere && state.needsCategory(product.name),
          ),
      ],
    ];
  }

  String? _distanceTo(TargetShop? shop, LatLng? position) {
    if (shop == null || position == null) return null;
    return shortDistance(calculateDistance(position, LatLng(shop.latitude, shop.longitude)));
  }

  Widget _buildProduct(
    Product product, {
    required bool isSelecting,
    required bool needsCategory,
    required String? categoryId,
    required ProductStatus? status,
  }) {
    final isLoggedIn = context.watch<SessionService>().isLoggedIn;
    void chooseCategory() => _chooseCategory(product.name, categoryId: categoryId);
    return ProductTile(
      key: ValueKey(product.id),
      name: product.name,
      category: CategoryStyle.fromCategoryId(categoryId),
      status: status,
      needsCategory: needsCategory,
      isSelecting: isSelecting,
      isSelected: _selectedIds.contains(product.id),
      actions: [
        if (needsCategory)
          MenuAction('Alege categoria', chooseCategory)
        else ...[
          if (isLoggedIn) MenuAction('Schimbă categoria', chooseCategory),
          MenuAction('Alege magazinul', () => _chooseStore([product])),
        ],
        MenuAction('Șterge produsul', () => _deleteProduct(product), isDangerous: true),
      ],
      onTap: isSelecting
          ? () => _toggleSelection(product)
          : needsCategory
          ? chooseCategory
          : null,
      onLongPress: () {
        if (_requireAccount()) _toggleSelection(product);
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

  Future<void> _deleteProduct(Product product) async {
    try {
      await context.read<ProductProvider>().deleteProduct(product.id!);
      _showMessage(
        'Produsul a fost șters.',
        action: SnackBarAction(label: 'Anulează', onPressed: () => _restoreProduct(product)),
      );
    } catch (e, s) {
      log('Could not delete the product.', name: 'HomeScreen', error: e, stackTrace: s);
      _showMessage(errorMessage(e));
    }
  }

  Future<void> _restoreProduct(Product product) async {
    try {
      await context.read<ProductProvider>().addProduct(
        product.name,
        store: StoreChoice.of(product),
      );
      _showMessage('Produsul e din nou în listă.');
    } catch (e, s) {
      log('Could not restore the product.', name: 'HomeScreen', error: e, stackTrace: s);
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
