package com.example.domain

import com.example.model.AlertAssetKey
import com.example.model.AlertRuleCondition
import com.example.model.CurrencyHolding
import com.example.model.GoldHolding
import com.example.model.GoldKarat
import com.example.model.MarketRates
import com.example.model.PortfolioState
import com.example.model.PriceAlertRule
import com.example.model.TransactionRecord
import com.example.model.TransactionType
import com.example.model.TriggeredAlert
import com.example.model.WalletAccount
import com.example.model.WalletProviderId
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

data class GoldHoldingMetrics(
    val currentUnitPriceEgp: Double,
    val currentValueEgp: Double,
    val costBasisEgp: Double,
    val profitLossEgp: Double,
    val profitLossPct: Double,
)

data class CurrencyHoldingMetrics(
    val currentRateEgp: Double,
    val currentValueEgp: Double,
    val costBasisEgp: Double,
    val profitLossEgp: Double,
    val profitLossPct: Double,
)

data class PortfolioSummary(
    val cashInHandEgp: Double,
    val eWalletsAndBankEgp: Double,
    val cashAndWalletsEgp: Double,
    val eWalletsOnlyEgp: Double,
    val goldValueEgp: Double,
    val goldCostEgp: Double,
    val goldPnlEgp: Double,
    val fxValueEgp: Double,
    val fxCostEgp: Double,
    val fxPnlEgp: Double,
    val totalNetWorthEgp: Double,
    val totalAssetPnlEgp: Double,
    val totalAssetPnlPct: Double,
)

data class CategoryExpenseSummary(
    val category: String,
    val amountEgp: Double,
    val pct: Double,
)

data class MonthlySummary(
    val monthKey: String,
    val totalIncomeEgp: Double,
    val totalExpensesEgp: Double,
    val totalFeesEgp: Double,
    val netCashflowEgp: Double,
    val transactionCount: Int,
    val expensesByCategory: List<CategoryExpenseSummary>,
)

enum class QuickTxAccountChannel {
    CASH,
    BANK,
    EWALLET,
    NONE,
}

object PortfolioMath {
    private val arEgLocale = Locale.forLanguageTag("ar-EG")

    fun getEffectiveGoldPriceEgp(
        karat: GoldKarat,
        rates: MarketRates,
        premiumPct: Double = rates.localGoldPremiumPct,
    ): Double {
        val multiplier = 1.0 + premiumPct / 100.0
        return when (karat) {
            GoldKarat.KARAT_24 -> rates.gold24kEgp * multiplier
            GoldKarat.KARAT_21 -> rates.gold21kEgp * multiplier
            GoldKarat.KARAT_18 -> rates.gold18kEgp * multiplier
            GoldKarat.POUND -> rates.goldPoundEgp * multiplier
        }
    }

    fun getGoldHoldingMetrics(holding: GoldHolding, rates: MarketRates): GoldHoldingMetrics {
        val currentUnitPriceEgp = getEffectiveGoldPriceEgp(holding.karatEnum, rates)
        val currentValueEgp = holding.quantity * currentUnitPriceEgp
        val costBasisEgp = holding.quantity * holding.avgBuyPriceEgp
        val profitLossEgp = currentValueEgp - costBasisEgp
        val profitLossPct = if (costBasisEgp > 0.0) (profitLossEgp / costBasisEgp) * 100.0 else 0.0
        return GoldHoldingMetrics(
            currentUnitPriceEgp = currentUnitPriceEgp,
            currentValueEgp = currentValueEgp,
            costBasisEgp = costBasisEgp,
            profitLossEgp = profitLossEgp,
            profitLossPct = profitLossPct,
        )
    }

    fun getCurrencyHoldingMetrics(holding: CurrencyHolding, rates: MarketRates): CurrencyHoldingMetrics {
        val currentRateEgp = rates.currencies[holding.currency] ?: holding.avgBuyRateEgp
        val currentValueEgp = holding.amount * currentRateEgp
        val costBasisEgp = holding.amount * holding.avgBuyRateEgp
        val profitLossEgp = currentValueEgp - costBasisEgp
        val profitLossPct = if (costBasisEgp > 0.0) (profitLossEgp / costBasisEgp) * 100.0 else 0.0
        return CurrencyHoldingMetrics(
            currentRateEgp = currentRateEgp,
            currentValueEgp = currentValueEgp,
            costBasisEgp = costBasisEgp,
            profitLossEgp = profitLossEgp,
            profitLossPct = profitLossPct,
        )
    }

    fun calculatePortfolioSummary(
        wallets: List<WalletAccount>,
        goldHoldings: List<GoldHolding>,
        currencyHoldings: List<CurrencyHolding>,
        rates: MarketRates,
    ): PortfolioSummary {
        var cashInHandEgp = 0.0
        var eWalletsAndBankEgp = 0.0
        var cashAndWalletsEgp = 0.0
        var eWalletsOnlyEgp = 0.0

        for (w in wallets) {
            cashAndWalletsEgp += w.balanceEgp
            val provider = w.providerEnum
            if (provider == WalletProviderId.CASH) {
                cashInHandEgp += w.balanceEgp
            } else {
                eWalletsAndBankEgp += w.balanceEgp
            }
            if (provider == WalletProviderId.VODAFONE_CASH ||
                provider == WalletProviderId.ETISALAT_CASH ||
                provider == WalletProviderId.ORANGE_CASH ||
                provider == WalletProviderId.WE_PAY ||
                provider == WalletProviderId.INSTAPAY
            ) {
                eWalletsOnlyEgp += w.balanceEgp
            }
        }

        var goldValueEgp = 0.0
        var goldCostEgp = 0.0
        for (g in goldHoldings) {
            val m = getGoldHoldingMetrics(g, rates)
            goldValueEgp += m.currentValueEgp
            goldCostEgp += m.costBasisEgp
        }

        var fxValueEgp = 0.0
        var fxCostEgp = 0.0
        for (fx in currencyHoldings) {
            val m = getCurrencyHoldingMetrics(fx, rates)
            fxValueEgp += m.currentValueEgp
            fxCostEgp += m.costBasisEgp
        }

        val goldPnlEgp = goldValueEgp - goldCostEgp
        val fxPnlEgp = fxValueEgp - fxCostEgp
        val totalAssetCost = goldCostEgp + fxCostEgp
        val totalAssetPnlEgp = goldPnlEgp + fxPnlEgp
        val totalAssetPnlPct = if (totalAssetCost > 0.0) (totalAssetPnlEgp / totalAssetCost) * 100.0 else 0.0

        return PortfolioSummary(
            cashInHandEgp = cashInHandEgp,
            eWalletsAndBankEgp = eWalletsAndBankEgp,
            cashAndWalletsEgp = cashAndWalletsEgp,
            eWalletsOnlyEgp = eWalletsOnlyEgp,
            goldValueEgp = goldValueEgp,
            goldCostEgp = goldCostEgp,
            goldPnlEgp = goldPnlEgp,
            fxValueEgp = fxValueEgp,
            fxCostEgp = fxCostEgp,
            fxPnlEgp = fxPnlEgp,
            totalNetWorthEgp = cashAndWalletsEgp + goldValueEgp + fxValueEgp,
            totalAssetPnlEgp = totalAssetPnlEgp,
            totalAssetPnlPct = totalAssetPnlPct,
        )
    }

    fun calculatePortfolioSummary(state: PortfolioState, rates: MarketRates): PortfolioSummary =
        calculatePortfolioSummary(state.wallets, state.goldHoldings, state.currencyHoldings, rates)

    fun getMonthKey(isoDate: String): String =
        if (isoDate.length >= 7) isoDate.substring(0, 7) else isoDate

    fun currentMonthKey(): String =
        YearMonth.now().toString()

    fun calculateMonthlySummary(
        transactions: List<TransactionRecord>,
        monthKey: String,
    ): MonthlySummary {
        var totalIncomeEgp = 0.0
        var totalExpensesEgp = 0.0
        var totalFeesEgp = 0.0
        var transactionCount = 0
        val categoryTotals = mutableMapOf<String, Double>()

        for (tx in transactions) {
            if (getMonthKey(tx.date) != monthKey) continue
            transactionCount += 1
            val fee = tx.feeEgp ?: 0.0
            totalFeesEgp += fee

            when (tx.typeEnum) {
                TransactionType.INCOME, TransactionType.ASSET_SELL -> {
                    totalIncomeEgp += tx.amountEgp
                }
                TransactionType.EXPENSE,
                TransactionType.TRANSFER,
                TransactionType.WITHDRAWAL,
                TransactionType.ASSET_BUY -> {
                    val outflow = tx.amountEgp + fee
                    totalExpensesEgp += outflow
                    categoryTotals[tx.category] = (categoryTotals[tx.category] ?: 0.0) + outflow
                }
            }
        }

        val expensesByCategory = categoryTotals.entries
            .map { (category, amountEgp) ->
                CategoryExpenseSummary(
                    category = category,
                    amountEgp = amountEgp,
                    pct = if (totalExpensesEgp > 0.0) (amountEgp / totalExpensesEgp) * 100.0 else 0.0,
                )
            }
            .sortedByDescending { it.amountEgp }

        return MonthlySummary(
            monthKey = monthKey,
            totalIncomeEgp = totalIncomeEgp,
            totalExpensesEgp = totalExpensesEgp,
            totalFeesEgp = totalFeesEgp,
            netCashflowEgp = totalIncomeEgp - totalExpensesEgp,
            transactionCount = transactionCount,
            expensesByCategory = expensesByCategory,
        )
    }

    fun getAlertAssetPriceEgp(asset: AlertAssetKey, rates: MarketRates): Double =
        when (asset) {
            AlertAssetKey.USD -> rates.currencies["USD"] ?: rates.usdToEgp
            AlertAssetKey.EUR -> rates.currencies["EUR"] ?: 0.0
            AlertAssetKey.SAR -> rates.currencies["SAR"] ?: 0.0
            AlertAssetKey.AED -> rates.currencies["AED"] ?: 0.0
            AlertAssetKey.GBP -> rates.currencies["GBP"] ?: 0.0
            AlertAssetKey.GOLD_24K -> getEffectiveGoldPriceEgp(GoldKarat.KARAT_24, rates)
            AlertAssetKey.GOLD_21K -> getEffectiveGoldPriceEgp(GoldKarat.KARAT_21, rates)
            AlertAssetKey.GOLD_18K -> getEffectiveGoldPriceEgp(GoldKarat.KARAT_18, rates)
            AlertAssetKey.GOLD_POUND -> getEffectiveGoldPriceEgp(GoldKarat.POUND, rates)
        }

    fun evaluatePriceAlerts(
        rules: List<PriceAlertRule>,
        rates: MarketRates,
        existingTriggered: List<TriggeredAlert>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Pair<List<TriggeredAlert>, List<PriceAlertRule>> {
        val newAlerts = mutableListOf<TriggeredAlert>()
        val updatedRules = mutableListOf<PriceAlertRule>()
        val nowIso = Instant.ofEpochMilli(nowMillis).toString()

        for (rule in rules) {
            if (!rule.enabled) {
                updatedRules.add(rule)
                continue
            }

            val assetKey = rule.assetEnum
            val currentPrice = getAlertAssetPriceEgp(assetKey, rates)
            if (currentPrice <= 0.0) {
                updatedRules.add(rule)
                continue
            }

            val baseline = if (rule.baselinePriceEgp > 0.0) rule.baselinePriceEgp else currentPrice
            val changePct = ((currentPrice - baseline) / baseline) * 100.0
            val absChangePct = abs(changePct)
            val label = assetKey.labelAr

            var shouldTrigger = false
            var title = ""
            var message = ""

            when (rule.conditionEnum) {
                AlertRuleCondition.PCT_CHANGE -> {
                    if (absChangePct >= rule.threshold) {
                        shouldTrigger = true
                        val dir = if (changePct >= 0) "ارتفاع" else "انخفاض"
                        title = "تنبيه تغير كبير في $label"
                        message = "شهد $label ${dir}اً بنسبة ${String.format(Locale.US, "%.2f", abs(changePct))}% ليصل إلى ${String.format(Locale.US, "%.2f", currentPrice)} ج.م."
                    }
                }
                AlertRuleCondition.ABOVE_PRICE -> {
                    if (currentPrice >= rule.threshold) {
                        shouldTrigger = true
                        title = "تجاوز السعر المستهدف: $label"
                        message = "ارتفع سعر $label فوق الحد المحدد (${String.format(Locale.US, "%.2f", rule.threshold)} ج.م) وسجل الآن ${String.format(Locale.US, "%.2f", currentPrice)} ج.م."
                    }
                }
                AlertRuleCondition.BELOW_PRICE -> {
                    if (currentPrice <= rule.threshold) {
                        shouldTrigger = true
                        title = "هبوط دون السعر المستهدف: $label"
                        message = "انخفض سعر $label دون الحد المحدد (${String.format(Locale.US, "%.2f", rule.threshold)} ج.م) وسجل الآن ${String.format(Locale.US, "%.2f", currentPrice)} ج.م."
                    }
                }
            }

            val recentDuplicate = existingTriggered.any { a ->
                val triggeredMs = runCatching { Instant.parse(a.triggeredAt).toEpochMilli() }.getOrDefault(0L)
                a.ruleId == rule.id &&
                    abs(a.currentPriceEgp - currentPrice) < 0.01 &&
                    nowMillis - triggeredMs < 10 * 60 * 1000L
            }

            if (shouldTrigger && !recentDuplicate) {
                val roundedPrice = round2(currentPrice)
                newAlerts.add(
                    TriggeredAlert(
                        id = "alert-${rule.id}-$nowMillis",
                        ruleId = rule.id,
                        asset = rule.asset,
                        title = title,
                        message = message,
                        previousPriceEgp = baseline,
                        currentPriceEgp = roundedPrice,
                        changePct = round2(changePct),
                        triggeredAt = nowIso,
                        read = false,
                    ),
                )
                updatedRules.add(
                    if (rule.conditionEnum == AlertRuleCondition.PCT_CHANGE) {
                        rule.copy(baselinePriceEgp = roundedPrice)
                    } else {
                        rule
                    },
                )
            } else {
                updatedRules.add(rule)
            }
        }

        return newAlerts to updatedRules
    }

    fun round2(value: Double): Double = round(value * 100.0) / 100.0

    fun formatEgp(amount: Double, showDecimals: Boolean = false): String {
        val nf = NumberFormat.getNumberInstance(arEgLocale).apply {
            minimumFractionDigits = if (showDecimals) 2 else 0
            maximumFractionDigits = if (showDecimals) 2 else 0
        }
        return nf.format(amount)
    }

    fun formatNumber(amount: Double, maxDecimals: Int = 2): String {
        val nf = NumberFormat.getNumberInstance(arEgLocale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = maxDecimals
        }
        return nf.format(amount)
    }

    fun formatArabicMonth(monthKey: String): String {
        return runCatching {
            val ym = YearMonth.parse(monthKey)
            val date = ym.atDay(1)
            date.format(DateTimeFormatter.ofPattern("MMMM yyyy", arEgLocale))
        }.getOrDefault(monthKey)
    }

    fun formatShortMonth(ym: YearMonth): String {
        return runCatching {
            ym.atDay(1).format(DateTimeFormatter.ofPattern("MMM", arEgLocale))
        }.getOrDefault(ym.monthValue.toString())
    }

    fun formatArabicDate(isoDate: String): String {
        return runCatching {
            val instant = Instant.parse(isoDate)
            val localDate = instant.atZone(ZoneId.systemDefault()).toLocalDate()
            localDate.format(DateTimeFormatter.ofPattern("d MMM yyyy", arEgLocale))
        }.getOrElse {
            runCatching {
                LocalDate.parse(isoDate.take(10))
                    .format(DateTimeFormatter.ofPattern("d MMM yyyy", arEgLocale))
            }.getOrDefault(isoDate.take(10))
        }
    }

    fun formatArabicDateTime(isoDate: String): String {
        return runCatching {
            val instant = Instant.parse(isoDate)
            val localDateTime = instant.atZone(ZoneId.systemDefault()).toLocalDateTime()
            localDateTime.format(DateTimeFormatter.ofPattern("d MMM، hh:mm a", arEgLocale))
        }.getOrDefault(isoDate)
    }

    fun formatTimeOnly(isoDate: String): String {
        return runCatching {
            val instant = Instant.parse(isoDate)
            val localTime = instant.atZone(ZoneId.systemDefault()).toLocalTime()
            localTime.format(DateTimeFormatter.ofPattern("hh:mm a", arEgLocale))
        }.getOrDefault("الآن")
    }
}
