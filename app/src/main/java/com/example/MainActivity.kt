package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.CigaraRepository
import com.example.ui.AuthScreen
import com.example.ui.HistoryScreen
import com.example.ui.MenuManagementScreen
import com.example.ui.PosScreen
import com.example.ui.ReportsScreen
import com.example.ui.SettingsScreen
import com.example.ui.SubscriptionLockOverlay
import com.example.ui.AdminDashboardScreen
import com.example.ui.ThermalReceiptDialog
import com.example.ui.signOutCigara
import com.example.ui.theme.CigaraPosTheme
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenLogo
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.RosePinkSoft
import com.example.ui.theme.SlateDark
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft
import com.example.viewmodel.PosViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

const val ROUTE_POS = "pos"
const val ROUTE_MENUS = "menus"
const val ROUTE_REPORTS = "reports"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"

private data class NavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val primaryDestinations = listOf(
    NavDestination(ROUTE_POS, "Kasir", Icons.Rounded.PointOfSale),
    NavDestination(ROUTE_MENUS, "Menu", Icons.Rounded.RestaurantMenu),
    NavDestination(ROUTE_REPORTS, "Laporan", Icons.Rounded.Assessment),
    NavDestination(ROUTE_HISTORY, "Riwayat", Icons.Rounded.History),
    NavDestination(ROUTE_SETTINGS, "Pengaturan", Icons.Rounded.Settings)
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CigaraPosTheme {
                CigaraAppRoot()
            }
        }
    }
}

@Composable
fun CigaraAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives transition */ })
    } else {
        key(user.uid) {
            CigaraAuthenticatedShell(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CigaraAuthenticatedShell(
    currentUserId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isAdmin = remember(userEmail) { CigaraRepository.isAdminEmail(userEmail) }

    val viewModel: PosViewModel = viewModel(
        key = "${currentUserId}_$isAdmin",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                PosViewModel(CigaraRepository(db), currentUserId, isAdmin)
            }
        }
    )

    // Probe server time when returning from background to prevent clock tampering
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var hasPaused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> hasPaused = true
                Lifecycle.Event.ON_RESUME -> {
                    if (hasPaused) {
                        hasPaused = false
                        viewModel.refreshServerClock()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val subSummary by viewModel.subscriptionSummary.collectAsStateWithLifecycle()
    val menusState by viewModel.menusState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val expensesState by viewModel.expensesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    val tenantsState by viewModel.tenantsState.collectAsStateWithLifecycle()
    val selectedTenant by viewModel.selectedTenant.collectAsStateWithLifecycle()
    val adminSubSummary by viewModel.adminSubscriptionSummary.collectAsStateWithLifecycle()
    val adminVouchersState by viewModel.adminVouchersState.collectAsStateWithLifecycle()
    val adminPaymentsState by viewModel.adminPaymentsState.collectAsStateWithLifecycle()

    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val orderType by viewModel.orderType.collectAsStateWithLifecycle()
    val tableNumber by viewModel.tableNumber.collectAsStateWithLifecycle()
    val discountMode by viewModel.discountMode.collectAsStateWithLifecycle()
    val discountInput by viewModel.discountInput.collectAsStateWithLifecycle()
    val cartTotals by viewModel.cartTotals.collectAsStateWithLifecycle()

    val reportPeriod by viewModel.reportPeriod.collectAsStateWithLifecycle()
    val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
    val filteredExpenses by viewModel.filteredExpenses.collectAsStateWithLifecycle()
    val financialSummary by viewModel.financialSummary.collectAsStateWithLifecycle()

    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val activeReceipt by viewModel.activeReceipt.collectAsStateWithLifecycle()

    var showManualRenewalSheet by remember { mutableStateOf(false) }
    var showAdminPosPreview by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_POS

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (!isAdmin && !subSummary.isReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ForestGreenLogo),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.cigara_logo),
                    contentDescription = "Cigara Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                CircularProgressIndicator(color = RosePink)
                Text(
                    text = "Memverifikasi lisensi server Cigara...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite
                )
            }
        }
        return
    }

    // Dedicated Admin role landing page (separate from POS Client UI)
    if (isAdmin && !showAdminPosPreview) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(innerPadding)
            ) {
                AdminDashboardScreen(
                    currentUserId = currentUserId,
                    adminEmail = userEmail,
                    tenantsState = tenantsState,
                    selectedTenant = selectedTenant,
                    subscriptionSummary = adminSubSummary,
                    vouchersState = adminVouchersState,
                    paymentsState = adminPaymentsState,
                    isBusy = isBusy,
                    onSelectTenant = viewModel::selectTenant,
                    onSwitchToPos = { showAdminPosPreview = true },
                    onSignOut = { signOutCigara(credentialManager, scope) },
                    onExtendDays = viewModel::adminExtend,
                    onSetExpiryMs = viewModel::adminSetExpiry,
                    onToggleLock = viewModel::adminSetLocked,
                    onGenerateVoucher = viewModel::adminCreateVoucher,
                    onUpdateBillingConfig = viewModel::adminUpdateBilling
                )
            }
        }
        return
    }

    if (isAdmin && showAdminPosPreview) {
        BackHandler { showAdminPosPreview = false }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useSideRail = maxWidth >= 680.dp

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (!useSideRail) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = ForestGreen,
                                titleContentColor = PureWhite
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.cigara_logo),
                                        contentDescription = "Cigara Logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Column {
                                        Text(
                                            text = "CIGARA - COFFEE AND EATERY",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PureWhite,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isAdmin) "Mode Kasir Admin • ${settings.cashierName}"
                                            else "Aktif ${subSummary.remainingDays} hari • ${settings.cashierName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RosePinkSoft
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (isAdmin) {
                                    TextButton(
                                        onClick = { showAdminPosPreview = false },
                                        colors = ButtonDefaults.textButtonColors(contentColor = RosePink),
                                        modifier = Modifier.testTag("back_to_admin_panel_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.AdminPanelSettings,
                                            contentDescription = "Kembali ke Panel Admin",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Admin", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!useSideRail) {
                        NavigationBar(containerColor = PureWhite) {
                            primaryDestinations.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentRoute == dest.route,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_POS) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ForestGreen,
                                        selectedTextColor = ForestGreen,
                                        indicatorColor = RosePinkSoft
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useSideRail) {
                        NavigationRail(
                            containerColor = ForestGreen,
                            contentColor = PureWhite,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Image(
                                painter = painterResource(id = R.drawable.cigara_logo),
                                contentDescription = "Logo Cigara Coffee and Eatery",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Text(
                                text = "CIGARA",
                                style = MaterialTheme.typography.labelMedium,
                                color = RosePink,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                            )

                            primaryDestinations.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentRoute == dest.route,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_POS) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = SlateDark,
                                        selectedTextColor = RosePink,
                                        indicatorColor = RosePink,
                                        unselectedIconColor = PureWhite,
                                        unselectedTextColor = PureWhite.copy(alpha = 0.85f)
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }

                            if (isAdmin) {
                                Spacer(modifier = Modifier.weight(1f))
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { showAdminPosPreview = false },
                                    icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Panel Admin") },
                                    label = { Text("Admin") },
                                    colors = NavigationRailItemDefaults.colors(
                                        unselectedIconColor = RosePink,
                                        unselectedTextColor = RosePink
                                    ),
                                    modifier = Modifier
                                        .padding(bottom = 12.dp)
                                        .testTag("rail_back_to_admin")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // H-5 Subscription Warning Banner (Client users only)
                        if (!isAdmin && subSummary.isHMinus5Warning) {
                            Surface(
                                color = WarningAmberSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("h5_warning_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Masa aktif sisa ${subSummary.remainingDays} hari lagi! Segera perpanjang agar kasir tetap aktif.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateDark
                                        )
                                    }
                                    TextButton(
                                        onClick = { showManualRenewalSheet = true },
                                        colors = ButtonDefaults.textButtonColors(contentColor = ForestGreen)
                                    ) {
                                        Text("Perpanjang", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_POS,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            composable(ROUTE_POS) {
                                PosScreen(
                                    menusState = menusState,
                                    selectedCategory = selectedCategory,
                                    searchQuery = searchQuery,
                                    cartItems = cartItems,
                                    orderType = orderType,
                                    tableNumber = tableNumber,
                                    discountMode = discountMode,
                                    discountInput = discountInput,
                                    cartTotals = cartTotals,
                                    settings = settings,
                                    isBusy = isBusy,
                                    onCategorySelect = viewModel::setCategory,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onAddToCart = viewModel::addToCart,
                                    onUpdateQty = viewModel::updateCartQuantity,
                                    onUpdateNote = viewModel::updateCartItemNote,
                                    onOrderTypeChange = viewModel::setOrderType,
                                    onTableNumberChange = viewModel::setTableNumber,
                                    onDiscountModeChange = viewModel::setDiscountMode,
                                    onDiscountInputChange = viewModel::setDiscountInput,
                                    onClearCart = viewModel::clearCart,
                                    onCheckout = viewModel::checkout
                                )
                            }

                            composable(ROUTE_MENUS) {
                                MenuManagementScreen(
                                    menusState = menusState,
                                    isBusy = isBusy,
                                    onSaveMenu = viewModel::saveMenuItem,
                                    onDeleteMenu = viewModel::deleteMenuItem
                                )
                            }

                            composable(ROUTE_REPORTS) {
                                ReportsScreen(
                                    period = reportPeriod,
                                    summary = financialSummary,
                                    transactions = filteredTransactions,
                                    expenses = filteredExpenses,
                                    isBusy = isBusy,
                                    onSelectPeriod = viewModel::setReportPeriod,
                                    onCustomDateRange = viewModel::setCustomDateRange,
                                    onAddExpense = viewModel::addExpense,
                                    onDeleteExpense = viewModel::deleteExpense
                                )
                            }

                            composable(ROUTE_HISTORY) {
                                HistoryScreen(
                                    transactionsState = transactionsState,
                                    isBusy = isBusy,
                                    onReprintReceipt = viewModel::openReceiptPreview,
                                    onDeleteTransaction = viewModel::deleteTransaction,
                                    onDeleteTransactionsBulk = viewModel::deleteTransactionsBulk
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    subscriptionSummary = subSummary,
                                    userEmail = userEmail,
                                    isBusy = isBusy,
                                    onSaveSettings = viewModel::updateSettings,
                                    onOpenRenewalSheet = { showManualRenewalSheet = true },
                                    onSignOut = {
                                        signOutCigara(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Non-dismissible Full Lock Screen when expired or suspended (Client users only)
        val sub = subSummary.status
        val shouldShowHardLock = !isAdmin && subSummary.isLockedOrExpired
        if (sub != null && (shouldShowHardLock || showManualRenewalSheet)) {
            SubscriptionLockOverlay(
                subscription = sub,
                isDismissible = !shouldShowHardLock && showManualRenewalSheet,
                isBusy = isBusy,
                onDismiss = { showManualRenewalSheet = false },
                onRefreshClock = viewModel::refreshServerClock,
                onRedeemVoucher = { code ->
                    viewModel.redeemVoucher(code) {
                        showManualRenewalSheet = false
                    }
                },
                onSignOut = {
                    showManualRenewalSheet = false
                    signOutCigara(credentialManager, scope)
                }
            )
        }

        // Thermal Receipt Preview & Print Modal
        activeReceipt?.let { receiptTx ->
            ThermalReceiptDialog(
                transaction = receiptTx,
                settings = settings,
                onDismiss = viewModel::dismissReceiptPreview
            )
        }
    }
}
