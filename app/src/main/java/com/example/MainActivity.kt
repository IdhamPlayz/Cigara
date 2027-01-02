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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.FirestoreProvider
import com.example.data.LocalPosRepository
import com.example.data.NetworkMonitor
import com.example.data.OpenBillManager
import com.example.data.PinConfig
import com.example.data.PinPreferencesManager
import com.example.model.UiState
import com.example.ui.AuthScreen
import com.example.ui.HistoryScreen
import com.example.ui.MenuManagementScreen
import com.example.ui.PosScreen
import com.example.ui.ReportsScreen
import com.example.ui.SettingsScreen
import com.example.ui.SubscriptionLockOverlay
import com.example.ui.AdminDashboardScreen
import com.example.ui.DashboardTopLeftNotification
import com.example.ui.PinLockScreen
import com.example.ui.ThermalReceiptDialog
import com.example.ui.signOutCigara
import com.example.ui.theme.CigaraPosTheme
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenLogo
import com.example.ui.theme.ForestGreenSoft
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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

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
    val context = LocalContext.current
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var isPinCashierUnlocked by rememberSaveable { mutableStateOf(false) }

    when {
        user != null -> {
            val isAdminEmail = remember(user.email) { CigaraRepository.isAdminEmail(user.email) }
            var isCheckingMainAccess by remember(user.uid) { mutableStateOf(!isAdminEmail) }
            var isSharedMainMember by remember(user.uid) { mutableStateOf(false) }

            LaunchedEffect(user.uid, user.email, isAdminEmail) {
                isPinCashierUnlocked = false
                if (!isAdminEmail) {
                    isCheckingMainAccess = true
                    CigaraRepository(FirestoreProvider.getDatabase(context))
                        .observeIsAuthorizedMainCashier(user.email)
                        .collect { authorized ->
                            isSharedMainMember = authorized
                            isCheckingMainAccess = false
                        }
                } else {
                    isSharedMainMember = false
                    isCheckingMainAccess = false
                }
            }

            if (isCheckingMainAccess) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ForestGreenLogo)
                        .padding(24.dp),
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
                            text = "Menghubungkan ke server Cigara...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite
                        )
                    }
                }
            } else {
                val resolvedStoreId = if (isSharedMainMember) {
                    LocalPosRepository.LOCAL_CASHIER_ID
                } else {
                    user.uid
                }
                key("${user.uid}_${resolvedStoreId}_$isSharedMainMember") {
                    CigaraAuthenticatedShell(
                        currentUserId = resolvedStoreId,
                        userEmail = user.email.orEmpty(),
                        isLocalPinMode = false,
                        isSharedMainStore = isSharedMainMember,
                        onExitLocalPinMode = {}
                    )
                }
            }
        }
        isPinCashierUnlocked -> {
            key(LocalPosRepository.LOCAL_CASHIER_ID) {
                CigaraAuthenticatedShell(
                    currentUserId = LocalPosRepository.LOCAL_CASHIER_ID,
                    userEmail = "",
                    isLocalPinMode = true,
                    isSharedMainStore = false,
                    onExitLocalPinMode = { isPinCashierUnlocked = false }
                )
            }
        }
        else -> {
            AuthScreen(
                onPinUnlocked = { isPinCashierUnlocked = true },
                onAdminGoogleAuthSuccess = { /* AuthStateListener drives transition */ }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CigaraAuthenticatedShell(
    currentUserId: String,
    userEmail: String,
    isLocalPinMode: Boolean,
    isSharedMainStore: Boolean = false,
    onExitLocalPinMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isAdmin = remember(userEmail, isLocalPinMode) {
        !isLocalPinMode && CigaraRepository.isAdminEmail(userEmail)
    }

    val viewModel: PosViewModel = viewModel(
        key = "${currentUserId}_${isAdmin}_${isLocalPinMode}_$isSharedMainStore",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val networkMonitor = NetworkMonitor(app)
                val dataSource = if (isLocalPinMode) {
                    LocalPosRepository.getInstance(app)
                } else {
                    CigaraRepository(FirestoreProvider.getDatabase(app))
                }
                val localStoreRepo = if (isAdmin) LocalPosRepository.getInstance(app) else null
                PosViewModel(
                    repository = dataSource,
                    currentUserId = currentUserId,
                    isAdminAccount = isAdmin,
                    networkMonitor = networkMonitor,
                    isLocalPinMode = isLocalPinMode,
                    localStoreRepository = localStoreRepo,
                    isSharedMainStore = isSharedMainStore
                )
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

    LaunchedEffect(currentUserId, isLocalPinMode) {
        viewModel.initializeAndSyncServerClock()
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
    val adminMonitorRange by viewModel.adminMonitorRange.collectAsStateWithLifecycle()
    val adminBranchSnapshot by viewModel.adminBranchSnapshot.collectAsStateWithLifecycle()
    val isMainStoreCloudActive by viewModel.isMainStoreCloudActive.collectAsStateWithLifecycle()
    val mainCashierMembersState by viewModel.mainCashierMembersState.collectAsStateWithLifecycle()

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
    val last7DaysSalesVolume by viewModel.last7DaysSalesVolume.collectAsStateWithLifecycle()

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingTransactionIds by viewModel.pendingTransactionIds.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val activeReceipt by viewModel.activeReceipt.collectAsStateWithLifecycle()
    val activeSplitReceipts by viewModel.activeSplitReceipts.collectAsStateWithLifecycle()
    val activeReceiptPendingSync by viewModel.activeReceiptPendingSync.collectAsStateWithLifecycle()
    val dashboardNotification by viewModel.dashboardNotification.collectAsStateWithLifecycle()

    var showManualRenewalSheet by remember { mutableStateOf(false) }
    var showAdminPosPreview by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_POS

    val pinManager = remember(context) { PinPreferencesManager(context) }
    val resolvedMainPinScope by pinManager.observeMainCashierPinScope()
        .collectAsStateWithLifecycle(initialValue = PinPreferencesManager.CASHIER_PIN_SCOPE)
    val pinScopeId = remember(currentUserId, isLocalPinMode, resolvedMainPinScope) {
        if (isLocalPinMode) resolvedMainPinScope else currentUserId
    }
    val openBillManager = remember(context, currentUserId) { OpenBillManager(context, currentUserId) }
    val openBills by openBillManager.billsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val cashierPinConfig by pinManager.observePinConfig(pinScopeId)
        .collectAsStateWithLifecycle(initialValue = PinConfig(isLoaded = false))
    var isSessionPinUnlocked by rememberSaveable(currentUserId, isLocalPinMode) {
        mutableStateOf(isLocalPinMode)
    }
    var pinFeedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        isLocalPinMode,
        isAdmin,
        pinScopeId,
        settings.cashierPinHash,
        settings.cashierPinLength,
        settings.cashierPinEnabled,
        settings.cashierPinUpdatedAtMs
    ) {
        if (!isLocalPinMode && !isAdmin && (settings.cashierPinUpdatedAtMs > 0L || settings.cashierPinHash.length == 64)) {
            val applied = pinManager.applyRemotePinIfNewer(
                userId = pinScopeId,
                remoteHash = settings.cashierPinHash,
                remoteLength = settings.cashierPinLength,
                remoteEnabled = settings.cashierPinEnabled,
                remoteUpdatedAtMs = settings.cashierPinUpdatedAtMs
            )
            if (applied && settings.cashierPinEnabled) {
                isSessionPinUnlocked = false
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }
    LaunchedEffect(pinFeedbackMessage) {
        pinFeedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            pinFeedbackMessage = null
        }
    }
    LaunchedEffect(dashboardNotification?.id, activeReceipt) {
        val currentNotif = dashboardNotification ?: return@LaunchedEffect
        if (activeReceipt != null) return@LaunchedEffect
        val timeoutMs = if (currentNotif.type == com.example.viewmodel.DashboardNotificationType.ORDER_ADDED) {
            2800L
        } else {
            4500L
        }
        delay(timeoutMs)
        viewModel.dismissDashboardNotification(currentNotif.id)
    }

    if (!isLocalPinMode && !isAdmin && (!subSummary.isReady || !cashierPinConfig.isLoaded || settings.userId != currentUserId)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ForestGreenLogo)
                .padding(24.dp),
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
                    text = if (isOnline) {
                        "Memverifikasi lisensi server Cigara..."
                    } else {
                        "Memuat data offline Cigara..."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite
                )
                if (!isOnline || statusMessage != null) {
                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = RosePinkSoft
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.initializeAndSyncServerClock() },
                            colors = ButtonDefaults.buttonColors(containerColor = RosePink, contentColor = SlateDark)
                        ) {
                            Text("Coba Lagi", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { signOutCigara(credentialManager, scope) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite)
                        ) {
                            Text("Keluar")
                        }
                    }
                }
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
                    onUpdateBillingConfig = viewModel::adminUpdateBilling,
                    onDownloadBackup = viewModel::exportDatabaseBackup,
                    onBackupFeedback = viewModel::notifyBackupResult,
                    onResetCashierPinToDefault = {
                        if (selectedTenant?.userId == LocalPosRepository.LOCAL_CASHIER_ID) {
                            scope.launch {
                                pinManager.resetCashierPinToDefault()
                                if (isMainStoreCloudActive) {
                                    viewModel.adminResetSelectedTenantPin(PinPreferencesManager.DEFAULT_PIN)
                                } else {
                                    viewModel.notifyBackupResult("PIN Kasir Lokal berhasil direset ke 1234.")
                                }
                            }
                        } else {
                            viewModel.adminResetSelectedTenantPin(PinPreferencesManager.DEFAULT_PIN)
                        }
                    },
                    onSetCustomCashierPin = { newPin ->
                        if (selectedTenant?.userId == LocalPosRepository.LOCAL_CASHIER_ID) {
                            scope.launch {
                                pinManager.adminSetCashierPin(newPin)
                                    .onSuccess {
                                        if (isMainStoreCloudActive) {
                                            viewModel.adminResetSelectedTenantPin(newPin)
                                        } else {
                                            viewModel.notifyBackupResult("PIN Kasir Lokal berhasil diperbarui ke PIN baru.")
                                        }
                                    }
                                    .onFailure { err ->
                                        viewModel.notifyBackupResult(err.localizedMessage ?: "Gagal mereset PIN Kasir.")
                                    }
                            }
                        } else {
                            viewModel.adminResetSelectedTenantPin(newPin)
                        }
                    },
                    adminMonitorRange = adminMonitorRange,
                    adminBranchSnapshot = adminBranchSnapshot,
                    onSelectAdminMonitorRange = viewModel::setAdminMonitorRange,
                    isMainStoreCloudActive = isMainStoreCloudActive,
                    mainCashierMembersState = mainCashierMembersState,
                    onActivateMainStoreCloud = {
                        scope.launch {
                            val localPinCfg = pinManager.getPinSnapshot(PinPreferencesManager.CASHIER_PIN_SCOPE)
                            val cloudPinHash = if (localPinCfg.isDefaultPin) {
                                PinPreferencesManager.computePinHash(
                                    LocalPosRepository.LOCAL_CASHIER_ID,
                                    PinPreferencesManager.DEFAULT_PIN
                                )
                            } else {
                                ""
                            }
                            viewModel.adminActivateMainStoreCloud(
                                pinHash = cloudPinHash,
                                pinLength = if (localPinCfg.isDefaultPin) PinPreferencesManager.DEFAULT_PIN.length else PinPreferencesManager.MIN_PIN_LENGTH,
                                pinEnabled = localPinCfg.isEnabled,
                                pinUpdatedAtMs = localPinCfg.updatedAtMs
                            )
                        }
                    },
                    onAddMainCashierEmail = viewModel::adminAddMainCashierEmail,
                    onRemoveMainCashierEmail = viewModel::adminRemoveMainCashierEmail,
                    onDeleteTenant = viewModel::adminDeleteTenant
                )
            }
        }
        return
    }

    // Daily PIN lock gate for Google-linked branch/store devices (stays signed in to Google)
    if (!isLocalPinMode && !isAdmin && cashierPinConfig.isLoaded && cashierPinConfig.isEnabled && !isSessionPinUnlocked) {
        PinLockScreen(
            storeName = settings.storeName,
            userEmail = userEmail,
            pinConfig = cashierPinConfig,
            onVerifyPin = { candidate -> pinManager.verifyPin(pinScopeId, candidate) },
            onUnlocked = { isSessionPinUnlocked = true },
            onResetAndSignOut = {
                scope.launch {
                    if (!isSharedMainStore) {
                        pinManager.clearPinCache(pinScopeId)
                    }
                    signOutCigara(credentialManager, scope)
                }
            }
        )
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
                                            text = when {
                                                isLocalPinMode -> "Kasir Offline (PIN) • ${settings.cashierName}"
                                                isSharedMainStore -> "Kasir Utama Cloud • ${settings.cashierName}"
                                                isAdmin -> "Mode Kasir Admin • ${settings.cashierName}"
                                                else -> "Aktif ${subSummary.remainingDays} hari • ${settings.cashierName}"
                                            },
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

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                        // Offline & Pending Sync Status Banner (Google cloud mode only)
                        if (!isLocalPinMode && (!isOnline || pendingSyncCount > 0)) {
                            val bannerColor = if (!isOnline) WarningAmberSoft else ForestGreenSoft
                            val iconTint = if (!isOnline) WarningAmber else ForestGreen
                            val bannerIcon = if (!isOnline) Icons.Rounded.CloudOff else Icons.Rounded.CloudSync
                            val bannerText = when {
                                !isOnline && pendingSyncCount > 0 ->
                                    "Mode Offline • $pendingSyncCount transaksi antri lokal & otomatis tersinkron"
                                !isOnline ->
                                    "Mode Offline • Transaksi disimpan lokal & otomatis tersinkron"
                                else ->
                                    "Menyinkronkan $pendingSyncCount transaksi offline ke Firebase..."
                            }
                            Surface(
                                color = bannerColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_sync_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = bannerIcon,
                                            contentDescription = if (!isOnline) "Mode offline" else "Menyinkronkan",
                                            tint = iconTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = bannerText,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateDark,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    if (isOnline && pendingSyncCount > 0) {
                                        TextButton(
                                            onClick = { viewModel.syncPendingWritesAndRefresh() },
                                            colors = ButtonDefaults.textButtonColors(contentColor = ForestGreen),
                                            modifier = Modifier.testTag("sync_now_button")
                                        ) {
                                            Text("Sinkronkan", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // H-5 Subscription Warning Banner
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
                                    last7DaysStats = last7DaysSalesVolume,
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
                                    onCheckout = viewModel::checkout,
                                    onSplitByItem = viewModel::checkoutSplitByItem,
                                    onSplitEqual = viewModel::checkoutSplitEqual,
                                    openBills = openBills,
                                    onSaveOpenBill = { label ->
                                        scope.launch {
                                            val saved = openBillManager.saveBill(
                                                label = label,
                                                orderType = orderType,
                                                tableNumber = tableNumber,
                                                discountMode = discountMode,
                                                discountInput = discountInput,
                                                cartItems = cartItems
                                            )
                                            viewModel.clearCart()
                                            viewModel.notifyBackupResult("Open Bill '${saved.label}' disimpan.")
                                        }
                                    },
                                    onResumeOpenBill = { bill ->
                                        scope.launch {
                                            val latestMenus = (menusState as? UiState.Success)?.data.orEmpty()
                                            val restoredItems = openBillManager.toCartItems(bill, latestMenus)
                                            openBillManager.deleteBill(bill.id)
                                            viewModel.restoreOpenBillCart(
                                                label = bill.label,
                                                orderType = bill.orderType,
                                                tableNumber = bill.tableNumber,
                                                discountMode = bill.discountMode,
                                                discountInput = bill.discountInput,
                                                items = restoredItems
                                            )
                                        }
                                    },
                                    onDeleteOpenBill = { billId ->
                                        scope.launch {
                                            openBillManager.deleteBill(billId)
                                            viewModel.notifyBackupResult("Open Bill dihapus.")
                                        }
                                    }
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
                                    last7DaysVolume = last7DaysSalesVolume,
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
                                    pendingTransactionIds = pendingTransactionIds,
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
                                    isLocalPinMode = isLocalPinMode,
                                    isSharedMainStore = isSharedMainStore,
                                    pinConfig = cashierPinConfig,
                                    onSaveSettings = viewModel::updateSettings,
                                    onSaveQrisImage = viewModel::updateQrisImage,
                                    onTogglePinEnabled = { enabled ->
                                        scope.launch {
                                            val updatedAtMs = pinManager.setPinEnabled(pinScopeId, enabled)
                                            if (!isLocalPinMode && !isAdmin) {
                                                val hash = pinManager.getPinHash(pinScopeId)
                                                viewModel.syncCashierPinToCloud(
                                                    pinHash = hash,
                                                    pinLength = cashierPinConfig.pinLength,
                                                    pinEnabled = enabled,
                                                    updatedAtMs = updatedAtMs
                                                )
                                            }
                                            pinFeedbackMessage = if (enabled) {
                                                "Kunci PIN harian diaktifkan."
                                            } else {
                                                "Kunci PIN harian dinonaktifkan."
                                            }
                                        }
                                    },
                                    onChangePin = { currentPin, newPin, onDone ->
                                        scope.launch {
                                            pinManager.changePin(pinScopeId, currentPin, newPin)
                                                .onSuccess { updatedAtMs ->
                                                    if (!isLocalPinMode && !isAdmin) {
                                                        val cleanNew = newPin.trim()
                                                        viewModel.syncCashierPinToCloud(
                                                            pinHash = PinPreferencesManager.computePinHash(pinScopeId, cleanNew),
                                                            pinLength = cleanNew.length,
                                                            pinEnabled = true,
                                                            updatedAtMs = updatedAtMs
                                                        )
                                                    }
                                                    onDone()
                                                    pinFeedbackMessage = if (!isLocalPinMode && !isAdmin) {
                                                        "PIN masuk diperbarui & tersinkron ke server."
                                                    } else {
                                                        "PIN masuk berhasil diperbarui."
                                                    }
                                                }
                                                .onFailure { err ->
                                                    pinFeedbackMessage = err.localizedMessage ?: "Gagal mengubah PIN."
                                                }
                                        }
                                    },
                                    onLockNow = {
                                        if (isLocalPinMode) {
                                            onExitLocalPinMode()
                                        } else {
                                            isSessionPinUnlocked = false
                                        }
                                    },
                                    onOpenRenewalSheet = { showManualRenewalSheet = true },
                                    onSignOut = {
                                        if (isLocalPinMode) {
                                            onExitLocalPinMode()
                                        } else {
                                            signOutCigara(credentialManager, scope)
                                        }
                                    }
                                )
                            }
                        }
                    }

                        DashboardTopLeftNotification(
                            notification = dashboardNotification,
                            onDismiss = { viewModel.dismissDashboardNotification() },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 12.dp, top = 12.dp, end = 12.dp)
                        )
                    }
                }
            }
        }

        // Non-dismissible Full Lock Screen when expired or suspended (or manual renewal modal from Settings)
        val sub = subSummary.status
        val shouldShowHardLock = !isAdmin && subSummary.isLockedOrExpired
        if (sub != null && (shouldShowHardLock || showManualRenewalSheet)) {
            SubscriptionLockOverlay(
                subscription = sub,
                isDismissible = !shouldShowHardLock && showManualRenewalSheet,
                isBusy = isBusy,
                isLocalPinMode = isLocalPinMode,
                onDismiss = { showManualRenewalSheet = false },
                onRefreshClock = viewModel::refreshServerClock,
                onRedeemVoucher = { code ->
                    viewModel.redeemVoucher(code) {
                        showManualRenewalSheet = false
                    }
                },
                onSignOut = {
                    showManualRenewalSheet = false
                    if (isLocalPinMode) {
                        onExitLocalPinMode()
                    } else {
                        signOutCigara(credentialManager, scope)
                    }
                }
            )
        }

        // Thermal Receipt Preview & Print Modal
        activeReceipt?.let { receiptTx ->
            ThermalReceiptDialog(
                transaction = receiptTx,
                settings = settings,
                isPendingSync = activeReceiptPendingSync || (receiptTx.id in pendingTransactionIds),
                splitReceipts = activeSplitReceipts,
                onDismiss = viewModel::dismissReceiptPreview
            )
        }
    }
}
