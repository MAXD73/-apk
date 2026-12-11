package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.EgyptianWallets
import com.example.domain.PortfolioMath
import com.example.model.GoldKarat
import com.example.model.GoldPriceSource
import com.example.model.MarketRates
import com.example.model.PortfolioState
import com.example.model.TransactionType
import com.example.ui.GoldMarketUiState
import com.example.ui.components.KhaznatyCard
import com.example.ui.components.KhaznatyTab
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.LocalKhaznatyColors
import com.example.ui.theme.monoNumStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    state: PortfolioState,
    rates: MarketRates,
    goldMarketState: GoldMarketUiState,
    onSelectGoldSource: (GoldPriceSource) -> Unit,
    onNavigate: (KhaznatyTab) -> Unit,
    onUpdateCashBalance: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalKhaznatyColors.current
    val summary = remember(state, rates) { PortfolioMath.calculatePortfolioSummary(state, rates) }
    val currentMonthKey = remember { PortfolioMath.currentMonthKey() }
    val monthly = remember(state.transactions, currentMonthKey) {
        PortfolioMath.calculateMonthlySummary(state.transactions, currentMonthKey)
    }

    var editingCash by remember { mutableStateOf(false) }
    var cashDraft by remember { mutableStateOf("") }

    val unreadAlerts = remember(state.triggeredAlerts) { state.triggeredAlerts.filter { !it.read } }
    val recentTx = remember(state.transactions) {
        state.transactions.sortedByDescending { it.date }.take(5)
    }

    val denom = if (summary.totalNetWorthEgp > 0.0) summary.totalNetWorthEgp else 1.0
    val cashShare = (summary.cashInHandEgp / denom) * 100.0
    val walletsShare = (summary.eWalletsAndBankEgp / denom) * 100.0
    val goldShare = (summary.goldValueEgp / denom) * 100.0
    val fxShare = (summary.fxValueEgp / denom) * 100.0

    val g24 = PortfolioMath.getEffectiveGoldPriceEgp(GoldKarat.KARAT_24, rates)
    val g21 = PortfolioMath.getEffectiveGoldPriceEgp(GoldKarat.KARAT_21, rates)
    val g18 = PortfolioMath.getEffectiveGoldPriceEgp(GoldKarat.KARAT_18, rates)
    val gPound = PortfolioMath.getEffectiveGoldPriceEgp(GoldKarat.POUND, rates)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (unreadAlerts.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = ext.goldAccent,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = unreadAlerts.first().title,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = unreadAlerts.first().message,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText,
                            )
                        }
                        Button(
                            onClick = { onNavigate(KhaznatyTab.ALERTS) },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("عرض (${unreadAlerts.size})", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Primary Focal Anchor: Net Worth + 4 Asset Classes + Stacked Bar
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Text(
                    text = "إجمالي صافي الثروة المقدرة · مقومة بالجنيه المصري",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = PortfolioMath.formatEgp(summary.totalNetWorthEgp),
                        style = monoNumStyle(MaterialTheme.typography.displaySmall),
                        modifier = Modifier.testTag("net_worth_value"),
                    )
                    Text(
                        text = "ج.م",
                        style = MaterialTheme.typography.titleMedium,
                        color = ext.mutedText,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val pnlPositive = summary.totalAssetPnlEgp >= 0.0
                val pnlColor = if (pnlPositive) ext.positive else ext.negative
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (pnlPositive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                        contentDescription = null,
                        tint = pnlColor,
                        modifier = Modifier.size(18.dp),
                    )
                    LtrMonoText(
                        text = "${if (pnlPositive) "+" else ""}${PortfolioMath.formatEgp(summary.totalAssetPnlEgp)} (${if (pnlPositive) "+" else ""}${String.format(Locale.US, "%.1f", summary.totalAssetPnlPct)}%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = pnlColor,
                    )
                    Text(
                        text = "ج.م · أرباح الذهب والعملات",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onNavigate(KhaznatyTab.WALLETS) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("تحويل أو سحب", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(KhaznatyTab.ASSETS) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("الذهب والعملات", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = ext.cardBorder)
                Spacer(modifier = Modifier.height(16.dp))

                // 2x2 Asset Class Grid
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Cash in Hand with inline edit
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = ext.subtleSurface,
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Payments,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text("كاش في اليد", style = MaterialTheme.typography.labelSmall)
                                    }
                                    LtrMonoText(
                                        text = "${String.format(Locale.US, "%.1f", cashShare)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.mutedText,
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (editingCash) {
                                    OutlinedTextField(
                                        value = cashDraft,
                                        onValueChange = { cashDraft = it },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cash_input"),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = {
                                                val v = cashDraft.toDoubleOrNull()
                                                if (v != null && v >= 0.0) {
                                                    onUpdateCashBalance(v)
                                                    editingCash = false
                                                }
                                            },
                                            modifier = Modifier.testTag("save_cash_button"),
                                        ) {
                                            Text("حفظ")
                                        }
                                        TextButton(onClick = { editingCash = false }) {
                                            Text("إلغاء")
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "${PortfolioMath.formatEgp(summary.cashInHandEgp)} ج.م",
                                        style = monoNumStyle(MaterialTheme.typography.titleMedium),
                                        modifier = Modifier.testTag("cash_in_hand_value"),
                                    )
                                    TextButton(
                                        onClick = {
                                            cashDraft = summary.cashInHandEgp.toInt().toString()
                                            editingCash = true
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.testTag("edit_cash_button"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("تعديل الكاش", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        AssetBreakdownMiniCard(
                            title = "المحافظ والبنوك",
                            sharePct = walletsShare,
                            amountEgp = summary.eWalletsAndBankEgp,
                            subtitle = "فودافون · اتصالات · إنستاباي",
                            subtitleColor = ext.mutedText,
                            icon = Icons.Rounded.Smartphone,
                            iconTint = ext.walletAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AssetBreakdownMiniCard(
                            title = "محفظة الذهب",
                            sharePct = goldShare,
                            amountEgp = summary.goldValueEgp,
                            subtitle = "${if (summary.goldPnlEgp >= 0) "ربح +" else "خسارة "}${PortfolioMath.formatEgp(summary.goldPnlEgp)} ج.م",
                            subtitleColor = if (summary.goldPnlEgp >= 0) ext.positive else ext.negative,
                            icon = Icons.Rounded.CurrencyExchange,
                            iconTint = ext.goldAccent,
                            modifier = Modifier.weight(1f),
                        )
                        AssetBreakdownMiniCard(
                            title = "العملات الأجنبية",
                            sharePct = fxShare,
                            amountEgp = summary.fxValueEgp,
                            subtitle = "${if (summary.fxPnlEgp >= 0) "ربح +" else "خسارة "}${PortfolioMath.formatEgp(summary.fxPnlEgp)} ج.م",
                            subtitleColor = if (summary.fxPnlEgp >= 0) ext.positive else ext.negative,
                            icon = Icons.Rounded.AccountBalance,
                            iconTint = ext.fxAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Stacked Allocation Bar
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ext.subtleSurface),
                ) {
                    val shares = listOf(
                        cashShare.coerceAtLeast(0.0) to MaterialTheme.colorScheme.primary,
                        walletsShare.coerceAtLeast(0.0) to ext.walletAccent,
                        goldShare.coerceAtLeast(0.0) to ext.goldAccent,
                        fxShare.coerceAtLeast(0.0) to ext.fxAccent,
                    ).filter { it.first > 0.2 }

                    shares.forEach { (w, color) ->
                        Box(
                            modifier = Modifier
                                .weight(w.toFloat())
                                .fillMaxHeight()
                                .background(color),
                        )
                    }
                }
            }
        }

        // Live Market Rates Strip
        item {
            val countdownText = String.format(
                Locale.US,
                "%02d:%02d",
                goldMarketState.secondsUntilRefresh / 60,
                goldMarketState.secondsUntilRefresh % 60,
            )
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("أسعار الذهب والعملات الحية", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${rates.source} · التحديث القادم $countdownText",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText,
                        )
                    }
                    TextButton(onClick = { onNavigate(KhaznatyTab.ASSETS) }) {
                        Text("التفاصيل")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GoldPriceSource.entries.forEach { src ->
                        FilterChip(
                            selected = goldMarketState.selectedSource == src,
                            onClick = { onSelectGoldSource(src) },
                            label = {
                                Text(
                                    text = src.shortLabelAr,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RateTile("الدولار (USD)", "${PortfolioMath.formatNumber(rates.currencies["USD"] ?: rates.usdToEgp, 2)} ج.م", Modifier.weight(1f))
                        RateTile("اليورو (EUR)", "${PortfolioMath.formatNumber(rates.currencies["EUR"] ?: 0.0, 2)} ج.م", Modifier.weight(1f))
                        RateTile("الريال (SAR)", "${PortfolioMath.formatNumber(rates.currencies["SAR"] ?: 0.0, 2)} ج.م", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RateTile("ذهب عيار 24", "${PortfolioMath.formatEgp(g24)} ج.م", Modifier.weight(1f), ext.goldAccent)
                        RateTile("ذهب عيار 21", "${PortfolioMath.formatEgp(g21)} ج.م", Modifier.weight(1f), ext.goldAccent)
                        RateTile("جنيه ذهب / 18", "${PortfolioMath.formatEgp(gPound)} · ${PortfolioMath.formatEgp(g18)}", Modifier.weight(1f))
                    }
                }
            }
        }

        // Monthly Snapshot & Quick Wallet Balances
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ملخص الشهر الحالي", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onNavigate(KhaznatyTab.ANALYTICS) }) {
                        Text("التفاصيل الكاملة")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("الدخل والأرباح", style = MaterialTheme.typography.labelSmall, color = ext.mutedText)
                        LtrMonoText(
                            text = "+${PortfolioMath.formatEgp(monthly.totalIncomeEgp)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.positive,
                        )
                    }
                    Column {
                        Text("المصروفات", style = MaterialTheme.typography.labelSmall, color = ext.mutedText)
                        LtrMonoText(
                            text = "-${PortfolioMath.formatEgp(monthly.totalExpensesEgp)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.negative,
                        )
                    }
                    Column {
                        Text("صافي التدفق", style = MaterialTheme.typography.labelSmall, color = ext.mutedText)
                        LtrMonoText(
                            text = "${if (monthly.netCashflowEgp >= 0) "+" else ""}${PortfolioMath.formatEgp(monthly.netCashflowEgp)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (monthly.netCashflowEgp >= 0) MaterialTheme.colorScheme.onSurface else ext.negative,
                        )
                    }
                }

                if (monthly.expensesByCategory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    monthly.expensesByCategory.take(4).forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(cat.category, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "${PortfolioMath.formatEgp(cat.amountEgp)} ج.م · ${cat.pct.toInt()}%",
                                style = monoNumStyle(MaterialTheme.typography.labelSmall),
                                color = ext.mutedText,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (cat.pct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = ext.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))
                Text("أرصدة المحافظ السريعة", style = MaterialTheme.typography.labelMedium, color = ext.mutedText)
                Spacer(modifier = Modifier.height(8.dp))
                state.wallets.take(4).chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { w ->
                            val meta = EgyptianWallets.metaFor(w.providerEnum)
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = ext.subtleSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meta.shortNameAr,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = w.phoneNumber ?: w.accountHint ?: "سيولة",
                                            style = monoNumStyle(MaterialTheme.typography.labelSmall),
                                            color = ext.mutedText,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = PortfolioMath.formatEgp(w.balanceEgp),
                                        style = monoNumStyle(MaterialTheme.typography.labelLarge),
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Recent Transactions
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("أحدث المعاملات", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onNavigate(KhaznatyTab.ANALYTICS) }) {
                        Text("عرض السجل")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (recentTx.isEmpty()) {
                    Text(
                        text = "لا توجد معاملات مسجلة بعد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    recentTx.forEachIndexed { idx, tx ->
                        val isCredit = tx.typeEnum == TransactionType.INCOME || tx.typeEnum == TransactionType.ASSET_SELL
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = CircleShape,
                                    color = (if (isCredit) ext.positive else ext.negative).copy(alpha = 0.14f),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isCredit) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                            contentDescription = null,
                                            tint = if (isCredit) ext.positive else ext.negative,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${tx.category} · ${PortfolioMath.formatArabicDate(tx.date)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.mutedText,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                LtrMonoText(
                                    text = "${if (isCredit) "+" else "-"}${PortfolioMath.formatEgp(tx.amountEgp + (tx.feeEgp ?: 0.0))} ج.م",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isCredit) ext.positive else MaterialTheme.colorScheme.onSurface,
                                )
                                if ((tx.feeEgp ?: 0.0) > 0.0) {
                                    Text(
                                        text = "رسوم ${PortfolioMath.formatEgp(tx.feeEgp!!)} ج.م",
                                        style = monoNumStyle(MaterialTheme.typography.labelSmall),
                                        color = ext.mutedText,
                                    )
                                }
                            }
                        }
                        if (idx < recentTx.lastIndex) {
                            HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetBreakdownMiniCard(
    title: String,
    sharePct: Double,
    amountEgp: Double,
    subtitle: String,
    subtitleColor: Color,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val ext = LocalKhaznatyColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ext.subtleSurface,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                    Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LtrMonoText(
                    text = "${String.format(Locale.US, "%.1f", sharePct)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${PortfolioMath.formatEgp(amountEgp)} ج.م",
                style = monoNumStyle(MaterialTheme.typography.titleMedium),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RateTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val ext = LocalKhaznatyColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ext.subtleSurface,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = monoNumStyle(MaterialTheme.typography.labelLarge),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
