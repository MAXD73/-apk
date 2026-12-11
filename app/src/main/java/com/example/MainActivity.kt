package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.LocalSecurityPreferences
import com.example.ui.PortfolioUiState
import com.example.ui.PortfolioViewModel
import com.example.ui.auth.AuthHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.components.KhaznatyTab
import com.example.ui.components.KhaznatyTopBar
import com.example.ui.components.NavIconWithBadge
import com.example.ui.components.OfflineBanner
import com.example.ui.components.QuickTransactionSheet
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.MonthlyAnalyticsScreen
import com.example.ui.screens.SecurityBackupScreen
import com.example.ui.screens.WalletsTransferScreen
import com.example.ui.theme.KhaznatyTheme
import com.example.ui.theme.LocalKhaznatyColors
import com.example.util.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            KhaznatyAppRoot()
        }
    }
}

@Composable
private fun KhaznatyAppRoot() {
    val context = LocalContext.current
    val prefs = remember(context) { LocalSecurityPreferences(context.applicationContext) }
    val persistedTheme by prefs.themeFlow.collectAsStateWithLifecycle(initialValue = "dark")

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    KhaznatyTheme(darkTheme = persistedTheme != "light") {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        } else {
            val uid = user.uid
            key(uid) {
                val vm: PortfolioViewModel = viewModel(
                    key = uid,
                    factory = PortfolioViewModel.factory(context, uid),
                )
                AuthenticatedKhaznatyApp(
                    vm = vm,
                    userEmail = user.email,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedKhaznatyApp(
    vm: PortfolioViewModel,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val marketRates by vm.marketRates.collectAsStateWithLifecycle()
    val goldMarketState by vm.goldMarketState.collectAsStateWithLifecycle()
    val isRefreshingRates by vm.isRefreshingRates.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val isLocked by vm.isLocked.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val securitySettings by vm.securitySettings.collectAsStateWithLifecycle()
    val snackMessage by vm.snackMessage.collectAsStateWithLifecycle()
    val cloudBackups by vm.cloudBackups.collectAsStateWithLifecycle()
    val isBackupBusy by vm.isBackupBusy.collectAsStateWithLifecycle()

    if (isLocked && securitySettings.pinEnabled) {
        LockScreen(
            security = securitySettings,
            onUnlock = vm::unlockApp,
        )
        return
    }

    var currentTab by remember { mutableStateOf(KhaznatyTab.DASHBOARD) }
    var quickTxOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackMessage) {
        val msg = snackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearSnackMessage()
    }

    BackHandler(enabled = currentTab != KhaznatyTab.DASHBOARD) {
        currentTab = KhaznatyTab.DASHBOARD
    }

    when (val state = uiState) {
        PortfolioUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text("جاري تحميل خزنتي...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        is PortfolioUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("تعذر تحميل البيانات", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = { vm.refreshRatesNow() }) {
                        Text("إعادة المحاولة")
                    }
                    OutlinedButton(
                        onClick = { AuthHelper.signOut(credentialManager, scope) },
                    ) {
                        Text("تسجيل الخروج")
                    }
                }
            }
        }

        is PortfolioUiState.Success -> {
            val portfolio = state.portfolio
            val unreadAlerts = remember(portfolio.triggeredAlerts) {
                portfolio.triggeredAlerts.count { !it.read }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        KhaznatyTopBar(
                            currentTab = currentTab,
                            lastUpdatedIso = marketRates.updatedAt,
                            isRefreshing = isRefreshingRates,
                            isDarkTheme = themeMode != "light",
                            pinEnabled = securitySettings.pinEnabled,
                            unreadAlertsCount = unreadAlerts,
                            onRefreshRates = vm::refreshRatesNow,
                            onToggleTheme = vm::toggleTheme,
                            onLockNow = vm::lockNow,
                            onOpenQuickTx = { quickTxOpen = true },
                        )
                    },
                    bottomBar = {
                        if (!useNavigationRail) {
                            NavigationBar(
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                KhaznatyTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { NavIconWithBadge(tab, unreadAlerts) },
                                        label = {
                                            Text(
                                                text = tab.shortTitleAr,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                KhaznatyTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { NavIconWithBadge(tab, unreadAlerts) },
                                        label = {
                                            Text(
                                                text = tab.shortTitleAr,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                            VerticalDivider(color = LocalKhaznatyColors.current.cardBorder)
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            OfflineBanner(visible = !isOnline)

                            when (currentTab) {
                                KhaznatyTab.DASHBOARD -> DashboardScreen(
                                    state = portfolio,
                                    rates = marketRates,
                                    goldMarketState = goldMarketState,
                                    onSelectGoldSource = vm::selectGoldSource,
                                    onNavigate = { currentTab = it },
                                    onUpdateCashBalance = vm::updateCashBalance,
                                )

                                KhaznatyTab.WALLETS -> WalletsTransferScreen(
                                    wallets = portfolio.wallets,
                                    security = securitySettings,
                                    onAddWallet = vm::addWallet,
                                    onDeleteWallet = vm::deleteWallet,
                                    onUpdateWalletBalance = vm::updateWalletBalance,
                                    onExecuteTransferOrWithdrawal = vm::executeTransferOrWithdrawal,
                                )

                                KhaznatyTab.ASSETS -> AssetsScreen(
                                    goldHoldings = portfolio.goldHoldings,
                                    currencyHoldings = portfolio.currencyHoldings,
                                    rates = marketRates,
                                    goldMarketState = goldMarketState,
                                    onSelectGoldSource = vm::selectGoldSource,
                                    onRefreshGoldNow = vm::refreshRatesNow,
                                    onAdjustGoldPremium = vm::adjustManualGoldPremium,
                                    onUpdateLocalGoldPremium = vm::updateLocalGoldPremium,
                                    onResetGoldPremiumToAuto = vm::resetGoldPremiumToAuto,
                                    onAddGold = vm::addGoldHolding,
                                    onDeleteGold = vm::deleteGoldHolding,
                                    onAddCurrency = vm::addCurrencyHolding,
                                    onDeleteCurrency = vm::deleteCurrencyHolding,
                                )

                                KhaznatyTab.ANALYTICS -> MonthlyAnalyticsScreen(
                                    state = portfolio,
                                    rates = marketRates,
                                    onDeleteTransaction = vm::deleteTransaction,
                                )

                                KhaznatyTab.ALERTS -> AlertsScreen(
                                    rules = portfolio.alertRules,
                                    triggeredAlerts = portfolio.triggeredAlerts,
                                    rates = marketRates,
                                    autoRefreshSeconds = portfolio.autoRefreshSeconds,
                                    onChangeAutoRefresh = vm::updateAutoRefresh,
                                    onAddRule = vm::addAlertRule,
                                    onToggleRule = vm::toggleAlertRule,
                                    onDeleteRule = vm::deleteAlertRule,
                                    onMarkAllRead = vm::markAllAlertsRead,
                                    onClearAlerts = vm::clearTriggeredAlerts,
                                )

                                KhaznatyTab.SECURITY -> SecurityBackupScreen(
                                    state = portfolio,
                                    cloudBackups = cloudBackups,
                                    isBackupBusy = isBackupBusy,
                                    userEmail = userEmail,
                                    onUpdateSecurity = vm::updateSecuritySettings,
                                    onLockNow = vm::lockNow,
                                    onExportBackupJson = vm::exportBackupJson,
                                    onImportBackupJson = vm::importBackupJson,
                                    onConfirmRestoreLocal = vm::confirmRestoreLocalBackup,
                                    onCreateCloudBackup = vm::createCloudBackup,
                                    onRestoreCloudBackup = vm::restoreCloudBackup,
                                    onDeleteCloudBackup = vm::deleteCloudBackup,
                                    onSignOut = { AuthHelper.signOut(credentialManager, scope) },
                                )
                            }
                        }
                    }
                }
            }

            QuickTransactionSheet(
                open = quickTxOpen,
                wallets = portfolio.wallets,
                onClose = { quickTxOpen = false },
                onSubmit = vm::submitQuickTransaction,
            )
        }
    }
}
