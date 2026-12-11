package com.example.domain

import androidx.compose.ui.graphics.Color
import com.example.model.WalletProviderId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class EgyptianWalletMeta(
    val id: WalletProviderId,
    val nameAr: String,
    val shortNameAr: String,
    val prefixes: List<String>,
    val accentColor: Color,
    val dailyLimitEgp: Double,
    val monthlyLimitEgp: Double,
    val transferFeeRate: Double,
    val minFeeEgp: Double,
    val maxFeeEgp: Double,
    val ussdMenu: String,
)

object EgyptianWallets {
    val providers: Map<WalletProviderId, EgyptianWalletMeta> = mapOf(
        WalletProviderId.VODAFONE_CASH to EgyptianWalletMeta(
            id = WalletProviderId.VODAFONE_CASH,
            nameAr = "فودافون كاش",
            shortNameAr = "فودافون",
            prefixes = listOf("010"),
            accentColor = Color(0xFFE60000),
            dailyLimitEgp = 60000.0,
            monthlyLimitEgp = 200000.0,
            transferFeeRate = 0.005,
            minFeeEgp = 1.0,
            maxFeeEgp = 15.0,
            ussdMenu = "*9#",
        ),
        WalletProviderId.ETISALAT_CASH to EgyptianWalletMeta(
            id = WalletProviderId.ETISALAT_CASH,
            nameAr = "اتصالات كاش (e& money)",
            shortNameAr = "اتصالات",
            prefixes = listOf("011"),
            accentColor = Color(0xFF16A34A),
            dailyLimitEgp = 60000.0,
            monthlyLimitEgp = 200000.0,
            transferFeeRate = 0.005,
            minFeeEgp = 1.0,
            maxFeeEgp = 15.0,
            ussdMenu = "*777#",
        ),
        WalletProviderId.ORANGE_CASH to EgyptianWalletMeta(
            id = WalletProviderId.ORANGE_CASH,
            nameAr = "أورنج كاش",
            shortNameAr = "أورنج",
            prefixes = listOf("012"),
            accentColor = Color(0xFFEA580C),
            dailyLimitEgp = 60000.0,
            monthlyLimitEgp = 200000.0,
            transferFeeRate = 0.005,
            minFeeEgp = 1.0,
            maxFeeEgp = 15.0,
            ussdMenu = "#115#",
        ),
        WalletProviderId.WE_PAY to EgyptianWalletMeta(
            id = WalletProviderId.WE_PAY,
            nameAr = "وي باي (WE Pay)",
            shortNameAr = "وي باي",
            prefixes = listOf("015"),
            accentColor = Color(0xFF7C3AED),
            dailyLimitEgp = 60000.0,
            monthlyLimitEgp = 200000.0,
            transferFeeRate = 0.005,
            minFeeEgp = 1.0,
            maxFeeEgp = 15.0,
            ussdMenu = "*322#",
        ),
        WalletProviderId.INSTAPAY to EgyptianWalletMeta(
            id = WalletProviderId.INSTAPAY,
            nameAr = "إنستاباي (InstaPay)",
            shortNameAr = "إنستاباي",
            prefixes = emptyList(),
            accentColor = Color(0xFF0284C7),
            dailyLimitEgp = 120000.0,
            monthlyLimitEgp = 400000.0,
            transferFeeRate = 0.0,
            minFeeEgp = 0.0,
            maxFeeEgp = 0.0,
            ussdMenu = "تطبيق InstaPay",
        ),
        WalletProviderId.BANK to EgyptianWalletMeta(
            id = WalletProviderId.BANK,
            nameAr = "حساب بنكي",
            shortNameAr = "بنك",
            prefixes = emptyList(),
            accentColor = Color(0xFF0F766E),
            dailyLimitEgp = 250000.0,
            monthlyLimitEgp = 1000000.0,
            transferFeeRate = 0.0,
            minFeeEgp = 0.0,
            maxFeeEgp = 0.0,
            ussdMenu = "تحويل بنكي",
        ),
        WalletProviderId.CASH to EgyptianWalletMeta(
            id = WalletProviderId.CASH,
            nameAr = "نقدي (كاش في اليد)",
            shortNameAr = "نقدي",
            prefixes = emptyList(),
            accentColor = Color(0xFF475569),
            dailyLimitEgp = 0.0,
            monthlyLimitEgp = 0.0,
            transferFeeRate = 0.0,
            minFeeEgp = 0.0,
            maxFeeEgp = 0.0,
            ussdMenu = "دفع يدوي",
        ),
    )

    fun metaFor(provider: WalletProviderId): EgyptianWalletMeta =
        providers[provider] ?: providers.getValue(WalletProviderId.CASH)

    fun normalizeEgyptianPhone(input: String): String {
        val arabicDigits = "٠١٢٣٤٥٦٧٨٩"
        val sb = StringBuilder()
        for (ch in input.trim()) {
            val idx = arabicDigits.indexOf(ch)
            if (idx != -1) {
                sb.append(idx)
            } else if (ch in '0'..'9') {
                sb.append(ch)
            }
        }
        var normalized = sb.toString()
        if (normalized.startsWith("20") && normalized.length == 12) {
            normalized = normalized.substring(1)
        } else if (normalized.startsWith("0020") && normalized.length == 14) {
            normalized = normalized.substring(3)
        }
        return normalized
    }

    private val egyptMobileRegex = Regex("^01[0125]\\d{8}$")

    fun isValidEgyptianMobile(phone: String): Boolean {
        val clean = normalizeEgyptianPhone(phone)
        return egyptMobileRegex.matches(clean)
    }

    fun detectEgyptianWalletFromPhone(phone: String): WalletProviderId? {
        val clean = normalizeEgyptianPhone(phone)
        return when {
            clean.startsWith("010") -> WalletProviderId.VODAFONE_CASH
            clean.startsWith("011") -> WalletProviderId.ETISALAT_CASH
            clean.startsWith("012") -> WalletProviderId.ORANGE_CASH
            clean.startsWith("015") -> WalletProviderId.WE_PAY
            else -> null
        }
    }

    fun estimateWalletFee(
        sourceProvider: WalletProviderId,
        recipientProvider: WalletProviderId?,
        amountEgp: Double,
        isWithdrawal: Boolean,
    ): Double {
        if (amountEgp <= 0.0) return 0.0
        if (sourceProvider == WalletProviderId.CASH ||
            sourceProvider == WalletProviderId.BANK ||
            sourceProvider == WalletProviderId.INSTAPAY
        ) {
            return 0.0
        }

        if (isWithdrawal) {
            // Standard Egyptian wallet ATM / branch withdrawal fee ~1% (min 3 EGP)
            return max(3.0, (amountEgp * 0.01).roundToInt().toDouble())
        }

        if (recipientProvider != null && sourceProvider == recipientProvider) {
            return 1.0
        }

        val meta = metaFor(sourceProvider)
        val rawFee = (amountEgp * meta.transferFeeRate).roundToInt().toDouble()
        return min(meta.maxFeeEgp, max(meta.minFeeEgp, rawFee))
    }

    fun buildWalletUssdCode(
        sourceProvider: WalletProviderId,
        isWithdrawal: Boolean,
        recipientPhone: String,
        amountEgp: Double,
    ): String? {
        val cleanPhone = normalizeEgyptianPhone(recipientPhone)
        val roundedAmount = amountEgp.roundToInt()

        return when (sourceProvider) {
            WalletProviderId.VODAFONE_CASH -> {
                if (isWithdrawal) {
                    "*9*3*$roundedAmount#"
                } else if (isValidEgyptianMobile(cleanPhone)) {
                    "*9*7*$cleanPhone*$roundedAmount#"
                } else {
                    "*9*7#"
                }
            }
            WalletProviderId.ETISALAT_CASH -> {
                if (isWithdrawal) {
                    "*777*3*$roundedAmount#"
                } else if (isValidEgyptianMobile(cleanPhone)) {
                    "*777*2*$cleanPhone*$roundedAmount#"
                } else {
                    "*777#"
                }
            }
            WalletProviderId.ORANGE_CASH -> if (isWithdrawal) "#115*4#" else "#115#"
            WalletProviderId.WE_PAY -> "*322#"
            else -> null
        }
    }

    fun isMobileWalletProvider(provider: WalletProviderId): Boolean =
        provider == WalletProviderId.VODAFONE_CASH ||
            provider == WalletProviderId.ETISALAT_CASH ||
            provider == WalletProviderId.ORANGE_CASH ||
            provider == WalletProviderId.WE_PAY
}
