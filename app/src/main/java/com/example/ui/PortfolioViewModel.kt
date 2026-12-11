package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.GoldCachePreferences
import com.example.data.LocalSecurityPreferences
import com.example.data.MarketRatesRepository
import com.example.data.NetworkMonitor
import com.example.data.PortfolioRepository
import com.example.data.SeedData
import com.example.domain.PortfolioMath
import com.example.domain.QuickTxAccountChannel
import com.example.model.AlertAssetKey
import com.example.model.AlertRuleCondition
import com.example.model.CloudBackupSummary
import com.example.model.ForeignCurrencyCode
import com.example.model.GoldKarat
import com.example.model.GoldMarketSnapshot
import com.example.model.GoldPriceSource
import com.example.model.LocalGoldPremiumInfo
import com.example.model.MarketRates
import com.example.model.PortfolioState
import com.example.model.PriceAlertRule
import com.example.model.SecuritySettings
import com.example.model.TransactionType
import com.example.model.WalletProviderId
import com.example.util.NotificationHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.round

sealed interface PortfolioUiState {
    data object Loading : PortfolioUiState
    data class Success(val portfolio: PortfolioState) : PortfolioUiState
    data class Error(val message: String) : PortfolioUiState
}

data class GoldMarketUiState(
    val selectedSource: GoldPriceSource = GoldPriceSource.ISAGHA,
    val lastLocalSource: GoldPriceSource = GoldPriceSource.ISAGHA,
    val snapshot: GoldMarketSnapshot = GoldMarketSnapshot(),
    val premiumInfo: LocalGoldPremiumInfo = LocalGoldPremiumInfo(
        referenceLocalSource = GoldPriceSource.ISAGHA,
        local21kEgp = null,
        global21kEgp = null,
        autoPremiumPercent = 0.0,
        autoDiffEgp = 0.0,
        appliedPremiumPercent = 0.0,
        isManualOverride = false,
    ),
    val secondsUntilRefresh: Int = (GoldCachePreferences.CACHE_TTL_MS / 1000L).toInt(),
    val isRefreshing: Boolean = false,
)

class PortfolioViewModel(
    private val appContext: Context,
    private val repository: PortfolioRepository,
    private val marketRatesRepository: MarketRatesRepository,
    private val goldCachePrefs: GoldCachePreferences,
    private val securityPrefs: LocalSecurityPreferences,
    networkMonitor: NetworkMonitor,
    @Suppress("unused") private val currentUserId: String,
) : ViewModel() {

    private val _marketRates = MutableStateFlow(SeedData.INITIAL_MARKET_RATES)
    val marketRates: StateFlow<MarketRates> = _marketRates.asStateFlow()

    private val _goldMarketState = MutableStateFlow(GoldMarketUiState())
    val goldMarketState: StateFlow<GoldMarketUiState> = _goldMarketState.asStateFlow()

    private val _isRefreshingRates = MutableStateFlow(false)
    val isRefreshingRates: StateFlow<Boolean> = _isRefreshingRates.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _snackMessage = MutableStateFlow<String?>(null)
    val snackMessage: StateFlow<String?> = _snackMessage.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private var lastLocalSource: GoldPriceSource = GoldPriceSource.ISAGHA
    private var isManualPremium: Boolean = false
    private var manualPremiumPct: Double = 0.0

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val securitySettings: StateFlow<SecuritySettings> = securityPrefs.securityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SecuritySettings())

    val themeMode: StateFlow<String> = securityPrefs.themeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "dark")

    val uiState: StateFlow<PortfolioUiState> = combine(
        repository.observePortfolioState(),
        securityPrefs.securityFlow,
    ) { portfolio, sec ->
        portfolio.copy(security = sec)
    }
        .map<PortfolioState, PortfolioUiState> { PortfolioUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(PortfolioUiState.Error(rootError.message ?: "تعذر تحميل بيانات المحفظة"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PortfolioUiState.Loading,
        )

    val cloudBackups: StateFlow<List<CloudBackupSummary>> = repository.observeCloudBackups()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            val initialSec = securityPrefs.securityFlow.first()
            if (initialSec.pinEnabled) {
                _isLocked.value = true
            }
        }
        viewModelScope.launch {
            repository.ensureInitialSeedIfNeeded()
        }

        // Restore 10-minute SharedPreferences cache immediately before hitting network
        val cachedPrefs = goldCachePrefs.loadState()
        lastLocalSource = cachedPrefs.lastLocalSource
        isManualPremium = cachedPrefs.isManualPremium
        manualPremiumPct = cachedPrefs.manualPremiumPct

        val cachedSnapshot = cachedPrefs.snapshot
        val nowMs = System.currentTimeMillis()
        val isCacheFresh = cachedSnapshot != null &&
            cachedSnapshot.lastUpdatedMs > 0L &&
            (nowMs - cachedSnapshot.lastUpdatedMs) < GoldCachePreferences.CACHE_TTL_MS

        if (cachedSnapshot != null) {
            applySnapshotState(
                snapshot = cachedSnapshot.copy(fromCache = true),
                selectedSource = cachedPrefs.selectedSource,
                nowMs = nowMs,
            )
        } else {
            _goldMarketState.value = _goldMarketState.value.copy(
                selectedSource = cachedPrefs.selectedSource,
                lastLocalSource = lastLocalSource,
            )
        }

        if (!isCacheFresh) {
            viewModelScope.launch {
                refreshRatesInternal(force = true)
            }
        }

        // Live 1-second countdown timer driving the 10-minute refresh cadence
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = _goldMarketState.value
                val lastUpdatedMs = current.snapshot.lastUpdatedMs
                if (lastUpdatedMs <= 0L) continue

                val remainingMs = (lastUpdatedMs + GoldCachePreferences.CACHE_TTL_MS) - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    _goldMarketState.value = current.copy(secondsUntilRefresh = 0)
                    val autoEnabled = (currentPortfolio()?.autoRefreshSeconds ?: 60) > 0
                    if (autoEnabled && !current.isRefreshing) {
                        refreshRatesInternal(force = true)
                    }
                } else {
                    _goldMarketState.value = current.copy(
                        secondsUntilRefresh = (remainingMs / 1000L).toInt().coerceAtLeast(0),
                    )
                }
            }
        }
    }

    fun clearSnackMessage() {
        _snackMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackMessage.value = msg
    }

    fun unlockApp() {
        _isLocked.value = false
    }

    fun lockNow() {
        if (securitySettings.value.pinEnabled) {
            _isLocked.value = true
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            val next = if (themeMode.value == "dark") "light" else "dark"
            securityPrefs.saveTheme(next)
            repository.updateTheme(next)
        }
    }

    fun selectGoldSource(source: GoldPriceSource) {
        goldCachePrefs.saveSelectedSource(source)
        if (source.isLocalEgyptianSource) {
            lastLocalSource = source
        }
        val currentSnapshot = _goldMarketState.value.snapshot
        applySnapshotState(
            snapshot = currentSnapshot,
            selectedSource = source,
            nowMs = System.currentTimeMillis(),
        )
    }

    fun adjustManualGoldPremium(deltaPct: Double) {
        val currentApplied = _goldMarketState.value.premiumInfo.appliedPremiumPercent
        val next = (round((currentApplied + deltaPct) * 100.0) / 100.0).coerceIn(-15.0, 30.0)
        updateLocalGoldPremium(next)
    }

    fun updateLocalGoldPremium(pct: Double) {
        val clamped = (round(pct * 100.0) / 100.0).coerceIn(-15.0, 30.0)
        isManualPremium = true
        manualPremiumPct = clamped
        goldCachePrefs.savePremiumSettings(isManual = true, manualPct = clamped)
        applySnapshotState(
            snapshot = _goldMarketState.value.snapshot,
            selectedSource = _goldMarketState.value.selectedSource,
            nowMs = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            repository.updateLocalGoldPremium(clamped)
        }
    }

    fun resetGoldPremiumToAuto() {
        isManualPremium = false
        manualPremiumPct = 0.0
        goldCachePrefs.savePremiumSettings(isManual = false, manualPct = 0.0)
        applySnapshotState(
            snapshot = _goldMarketState.value.snapshot,
            selectedSource = _goldMarketState.value.selectedSource,
            nowMs = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            repository.updateLocalGoldPremium(0.0)
        }
    }

    fun refreshRatesNow() {
        viewModelScope.launch {
            refreshRatesInternal(force = true)
        }
    }

    private suspend fun refreshRatesInternal(force: Boolean) {
        _isRefreshingRates.value = true
        _goldMarketState.value = _goldMarketState.value.copy(isRefreshing = true)
        try {
            val snapshot = marketRatesRepository.fetchLiveGoldSnapshot(forceRefresh = force)
            val nowMs = System.currentTimeMillis()
            val selectedSource = _goldMarketState.value.selectedSource
            applySnapshotState(snapshot = snapshot, selectedSource = selectedSource, nowMs = nowMs)

            val freshRates = _marketRates.value
            val portfolio = (uiState.value as? PortfolioUiState.Success)?.portfolio
            if (!freshRates.cached && portfolio != null && portfolio.alertRules.isNotEmpty()) {
                val (newAlerts, updatedRules) = PortfolioMath.evaluatePriceAlerts(
                    rules = portfolio.alertRules,
                    rates = freshRates,
                    existingTriggered = portfolio.triggeredAlerts,
                )
                if (newAlerts.isNotEmpty()) {
                    repository.applyEvaluatedAlerts(newAlerts, updatedRules, portfolio.alertRules)
                    newAlerts.forEach { alert ->
                        NotificationHelper.showPriceAlertNotification(
                            context = appContext,
                            title = alert.title,
                            message = alert.message,
                        )
                    }
                }
            }
        } finally {
            _isRefreshingRates.value = false
            _goldMarketState.value = _goldMarketState.value.copy(isRefreshing = false)
        }
    }

    private fun applySnapshotState(
        snapshot: GoldMarketSnapshot,
        selectedSource: GoldPriceSource,
        nowMs: Long,
    ) {
        val premiumInfo = MarketRatesRepository.computeLocalPremiumInfo(
            snapshot = snapshot,
            selectedSource = selectedSource,
            lastLocalSource = lastLocalSource,
            isManualOverride = isManualPremium,
            manualPremiumPct = manualPremiumPct,
        )
        val remainingSec = if (snapshot.lastUpdatedMs > 0L) {
            ((snapshot.lastUpdatedMs + GoldCachePreferences.CACHE_TTL_MS - nowMs) / 1000L)
                .toInt()
                .coerceIn(0, (GoldCachePreferences.CACHE_TTL_MS / 1000L).toInt())
        } else {
            (GoldCachePreferences.CACHE_TTL_MS / 1000L).toInt()
        }

        _goldMarketState.value = _goldMarketState.value.copy(
            selectedSource = selectedSource,
            lastLocalSource = lastLocalSource,
            snapshot = snapshot,
            premiumInfo = premiumInfo,
            secondsUntilRefresh = remainingSec,
        )

        _marketRates.value = MarketRatesRepository.resolveMarketRates(
            snapshot = snapshot,
            selectedSource = selectedSource,
            lastLocalSource = lastLocalSource,
            isManualPremium = isManualPremium,
            manualPremiumPct = manualPremiumPct,
        )
    }

    fun updateCashBalance(newBalanceEgp: Double) {
        val wallets = currentPortfolio()?.wallets ?: return
        viewModelScope.launch {
            repository.setCashInHand(newBalanceEgp, wallets)
                .onFailure { _snackMessage.value = "تعذر تحديث رصيد الكاش" }
        }
    }

    fun addWallet(
        name: String,
        provider: WalletProviderId,
        phoneNumber: String?,
        accountHint: String?,
        balanceEgp: Double,
    ) {
        viewModelScope.launch {
            repository.addWallet(name, provider, phoneNumber, accountHint, balanceEgp)
                .onSuccess { _snackMessage.value = "تمت إضافة المحفظة بنجاح" }
                .onFailure { _snackMessage.value = "تعذر إضافة المحفظة" }
        }
    }

    fun updateWalletBalance(walletId: String, newBalanceEgp: Double) {
        viewModelScope.launch {
            repository.updateWalletBalance(walletId, newBalanceEgp)
                .onFailure { _snackMessage.value = "تعذر تحديث الرصيد" }
        }
    }

    fun deleteWallet(walletId: String) {
        viewModelScope.launch {
            repository.deleteWallet(walletId)
                .onSuccess { _snackMessage.value = "تم حذف المحفظة" }
                .onFailure { _snackMessage.value = "تعذر حذف المحفظة" }
        }
    }

    fun executeTransferOrWithdrawal(
        mode: String,
        sourceWalletId: String,
        amountEgp: Double,
        feeEgp: Double,
        recipientPhone: String?,
        recipientProvider: WalletProviderId?,
        note: String?,
        depositCategory: String?,
        addToCashInHand: Boolean,
        onCompleted: (Boolean) -> Unit = {},
    ) {
        val wallets = currentPortfolio()?.wallets ?: emptyList()
        viewModelScope.launch {
            val result = repository.executeTransferOrWithdrawal(
                mode = mode,
                sourceWalletId = sourceWalletId,
                amountEgp = amountEgp,
                feeEgp = feeEgp,
                recipientPhone = recipientPhone,
                recipientProvider = recipientProvider,
                note = note,
                depositCategory = depositCategory,
                addToCashInHand = addToCashInHand,
                currentWallets = wallets,
            )
            result.onFailure { _snackMessage.value = "تعذر تنفيذ العملية" }
            onCompleted(result.isSuccess)
        }
    }

    fun submitQuickTransaction(
        type: TransactionType,
        category: String,
        title: String,
        amountEgp: Double,
        accountChannel: QuickTxAccountChannel,
        walletId: String?,
        dateIso: String,
        notes: String?,
    ) {
        val wallets = currentPortfolio()?.wallets ?: emptyList()
        viewModelScope.launch {
            repository.executeQuickTransaction(
                type = type,
                category = category,
                title = title,
                amountEgp = amountEgp,
                accountChannel = accountChannel,
                walletId = walletId,
                dateIso = dateIso,
                notes = notes,
                currentWallets = wallets,
            )
                .onSuccess { _snackMessage.value = "تم تسجيل المعاملة بنجاح" }
                .onFailure { _snackMessage.value = "تعذر تسجيل المعاملة" }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
                .onFailure { _snackMessage.value = "تعذر حذف المعاملة" }
        }
    }

    fun addGoldHolding(
        label: String,
        karat: GoldKarat,
        quantity: Double,
        avgBuyPriceEgp: Double,
        purchasedAt: String,
    ) {
        viewModelScope.launch {
            repository.addGoldHolding(label, karat, quantity, avgBuyPriceEgp, purchasedAt)
                .onSuccess { _snackMessage.value = "تم حفظ الذهب بنجاح" }
                .onFailure { _snackMessage.value = "تعذر إضافة الذهب" }
        }
    }

    fun deleteGoldHolding(holdingId: String) {
        viewModelScope.launch {
            repository.deleteGoldHolding(holdingId)
                .onFailure { _snackMessage.value = "تعذر حذف الذهب" }
        }
    }

    fun addCurrencyHolding(
        currency: ForeignCurrencyCode,
        amount: Double,
        avgBuyRateEgp: Double,
        note: String?,
    ) {
        viewModelScope.launch {
            repository.addCurrencyHolding(currency, amount, avgBuyRateEgp, note)
                .onSuccess { _snackMessage.value = "تمت إضافة العملة الأجنبية" }
                .onFailure { _snackMessage.value = "تعذر إضافة العملة" }
        }
    }

    fun deleteCurrencyHolding(holdingId: String) {
        viewModelScope.launch {
            repository.deleteCurrencyHolding(holdingId)
                .onFailure { _snackMessage.value = "تعذر حذف العملة" }
        }
    }

    fun updateAutoRefresh(seconds: Int) {
        viewModelScope.launch {
            repository.updateAutoRefresh(seconds)
        }
    }

    fun addAlertRule(
        asset: AlertAssetKey,
        condition: AlertRuleCondition,
        threshold: Double,
    ) {
        val currentPrice = PortfolioMath.round2(PortfolioMath.getAlertAssetPriceEgp(asset, _marketRates.value))
        viewModelScope.launch {
            repository.addAlertRule(asset, condition, threshold, currentPrice)
                .onSuccess { _snackMessage.value = "تمت إضافة قاعدة التنبيه" }
                .onFailure { _snackMessage.value = "تعذر إضافة قاعدة التنبيه" }
        }
    }

    fun toggleAlertRule(rule: PriceAlertRule) {
        viewModelScope.launch {
            repository.toggleAlertRule(rule)
        }
    }

    fun deleteAlertRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteAlertRule(ruleId)
        }
    }

    fun markAllAlertsRead() {
        val alerts = currentPortfolio()?.triggeredAlerts ?: return
        viewModelScope.launch {
            repository.markAllAlertsRead(alerts)
        }
    }

    fun clearTriggeredAlerts() {
        val alerts = currentPortfolio()?.triggeredAlerts ?: return
        viewModelScope.launch {
            repository.clearTriggeredAlerts(alerts)
        }
    }

    fun updateSecuritySettings(next: SecuritySettings) {
        viewModelScope.launch {
            securityPrefs.saveSecurity(next)
        }
    }

    fun exportBackupJson(): String? {
        val portfolio = currentPortfolio() ?: return null
        val json = repository.serializeStateToJson(portfolio)
        viewModelScope.launch {
            repository.markBackedUp()
        }
        return json
    }

    fun importBackupJson(rawJson: String, onParsed: (com.example.model.PortfolioBackupJson) -> Unit, onError: (String) -> Unit) {
        runCatching {
            repository.parseBackupJson(rawJson)
        }.onSuccess { parsed ->
            onParsed(parsed)
        }.onFailure { err ->
            onError(err.message ?: "تعذر قراءة ملف النسخة الاحتياطية")
        }
    }

    fun confirmRestoreLocalBackup(parsed: com.example.model.PortfolioBackupJson, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = repository.restoreFromBackupJson(parsed)
            _isBackupBusy.value = false
            res.onSuccess { _snackMessage.value = "تمت استعادة البيانات من الملف المحلي بنجاح" }
                .onFailure { _snackMessage.value = "فشلت استعادة النسخة المحلية" }
            onDone(res.isSuccess)
        }
    }

    fun createCloudBackup(onDone: (Result<String>) -> Unit = {}) {
        val portfolio = currentPortfolio() ?: return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = repository.createCloudBackup(portfolio)
            _isBackupBusy.value = false
            res.onSuccess { name -> _snackMessage.value = "تم رفع النسخة السحابية: $name" }
                .onFailure { _snackMessage.value = "تعذر رفع النسخة السحابية" }
            onDone(res)
        }
    }

    fun restoreCloudBackup(backupId: String, name: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = repository.restoreFromCloudBackup(backupId)
            _isBackupBusy.value = false
            res.onSuccess { _snackMessage.value = "تمت استعادة النسخة \"$name\" بنجاح" }
                .onFailure { _snackMessage.value = "تعذر استعادة النسخة السحابية" }
            onDone(res.isSuccess)
        }
    }

    fun deleteCloudBackup(backupId: String, name: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = repository.deleteCloudBackup(backupId)
            _isBackupBusy.value = false
            res.onSuccess { _snackMessage.value = "تم حذف النسخة \"$name\"" }
                .onFailure { _snackMessage.value = "تعذر حذف النسخة السحابية" }
            onDone(res.isSuccess)
        }
    }

    private fun currentPortfolio(): PortfolioState? =
        (uiState.value as? PortfolioUiState.Success)?.portfolio

    companion object {
        fun factory(context: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val appCtx = context.applicationContext
                    val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                    val cachePrefs = GoldCachePreferences(appCtx)
                    PortfolioViewModel(
                        appContext = appCtx,
                        repository = PortfolioRepository(db),
                        marketRatesRepository = MarketRatesRepository(cachePrefs),
                        goldCachePrefs = cachePrefs,
                        securityPrefs = LocalSecurityPreferences(appCtx),
                        networkMonitor = NetworkMonitor(appCtx),
                        currentUserId = currentUserId,
                    )
                }
            }
    }
}
