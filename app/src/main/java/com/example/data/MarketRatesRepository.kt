package com.example.data

import com.example.BuildConfig
import com.example.model.GlobalGoldSpotPrices
import com.example.model.GoldMarketSnapshot
import com.example.model.GoldPriceSource
import com.example.model.KaratPricePair
import com.example.model.LocalGoldPremiumInfo
import com.example.model.MarketRates
import com.example.model.ScrapedGoldSourcePrices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.math.round

class MarketRatesRepository(
    private val cachePrefs: GoldCachePreferences? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastSnapshot: GoldMarketSnapshot? = null

    fun loadCachedSnapshotIfFresh(nowMs: Long = System.currentTimeMillis()): GoldMarketSnapshot? {
        val mem = lastSnapshot
        if (mem != null && mem.lastUpdatedMs > 0L && nowMs - mem.lastUpdatedMs < CACHE_TTL_MS) {
            return mem.copy(fromCache = true)
        }
        val persisted = cachePrefs?.loadState()?.snapshot ?: return null
        return if (persisted.lastUpdatedMs > 0L && nowMs - persisted.lastUpdatedMs < CACHE_TTL_MS) {
            lastSnapshot = persisted
            persisted.copy(fromCache = true)
        } else {
            null
        }
    }

    fun loadAnyCachedSnapshot(): GoldMarketSnapshot? =
        lastSnapshot ?: cachePrefs?.loadState()?.snapshot

    suspend fun fetchLiveGoldSnapshot(forceRefresh: Boolean = false): GoldMarketSnapshot =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                loadCachedSnapshotIfFresh(now)?.let { return@withContext it }
            }

            val previousSnapshot = loadAnyCachedSnapshot()

            val result = coroutineScope {
                val isaghaDeferred = async {
                    scrapeLocalGoldSource(GoldPriceSource.ISAGHA, ISAGHA_URL, sellFirst = true, nowMs = now)
                }
                val bullionDeferred = async {
                    scrapeLocalGoldSource(GoldPriceSource.GOLD_BULLION, GOLD_BULLION_URL, sellFirst = true, nowMs = now)
                }
                val edahabDeferred = async {
                    scrapeLocalGoldSource(GoldPriceSource.EDAHAB, EDAHAB_URL, sellFirst = true, nowMs = now)
                }
                val fxDeferred = async { fetchFxRates() }
                val goldPriceDevDeferred = async { fetchGoldPriceDevXauEgp() }
                val fallbackXauUsdDeferred = async { fetchGoldUsdPerOunceFallback() }

                val scrapedIsagha = isaghaDeferred.await()
                val scrapedBullion = bullionDeferred.await()
                val scrapedEdahab = edahabDeferred.await()
                val fx = fxDeferred.await()
                val goldPriceDevOunceEgp = goldPriceDevDeferred.await()
                val fallbackXauUsd = fallbackXauUsdDeferred.await()

                val usdToEgp = fx?.first ?: previousSnapshot?.fxUsdToEgp ?: SeedData.INITIAL_MARKET_RATES.usdToEgp
                val currencies = fx?.second ?: previousSnapshot?.fxCurrencies ?: SeedData.INITIAL_MARKET_RATES.currencies
                val goldUsdPerOunce = fallbackXauUsd ?: previousSnapshot?.fxGoldUsdPerOunce ?: SeedData.INITIAL_MARKET_RATES.goldUsdPerOunce

                val globalSpot = when {
                    goldPriceDevOunceEgp != null && goldPriceDevOunceEgp > 10_000.0 -> {
                        buildGlobalSpot(ounceEgp = goldPriceDevOunceEgp, fetchedAtMs = now, fromGoldPriceDev = true)
                    }
                    goldUsdPerOunce > 100.0 && usdToEgp > 1.0 -> {
                        buildGlobalSpot(
                            ounceEgp = goldUsdPerOunce * usdToEgp,
                            fetchedAtMs = now,
                            fromGoldPriceDev = false,
                        )
                    }
                    else -> previousSnapshot?.globalSpot
                }

                // Merge with previous scraped data if a site temporarily failed, marking stale status
                val mergedSources = mapOf(
                    GoldPriceSource.ISAGHA to mergeScrapedOrPrevious(scrapedIsagha, previousSnapshot?.sources?.get(GoldPriceSource.ISAGHA)),
                    GoldPriceSource.GOLD_BULLION to mergeScrapedOrPrevious(scrapedBullion, previousSnapshot?.sources?.get(GoldPriceSource.GOLD_BULLION)),
                    GoldPriceSource.EDAHAB to mergeScrapedOrPrevious(scrapedEdahab, previousSnapshot?.sources?.get(GoldPriceSource.EDAHAB)),
                )

                GoldMarketSnapshot(
                    sources = mergedSources,
                    globalSpot = globalSpot,
                    fxUsdToEgp = round2(usdToEgp),
                    fxCurrencies = currencies,
                    fxGoldUsdPerOunce = round2(goldUsdPerOunce),
                    lastUpdatedMs = now,
                    fromCache = false,
                )
            }

            lastSnapshot = result
            cachePrefs?.saveSnapshot(result)
            result
        }

    suspend fun fetchLiveRates(
        localGoldPremiumPct: Double = 0.0,
        forceRefresh: Boolean = false,
        selectedSource: GoldPriceSource = GoldPriceSource.ISAGHA,
        lastLocalSource: GoldPriceSource = GoldPriceSource.ISAGHA,
        isManualPremium: Boolean = false,
        manualPremiumPct: Double = localGoldPremiumPct,
    ): MarketRates {
        val snapshot = fetchLiveGoldSnapshot(forceRefresh = forceRefresh)
        return resolveMarketRates(
            snapshot = snapshot,
            selectedSource = selectedSource,
            lastLocalSource = lastLocalSource,
            isManualPremium = isManualPremium,
            manualPremiumPct = manualPremiumPct,
        )
    }

    private fun mergeScrapedOrPrevious(
        fresh: ScrapedGoldSourcePrices,
        previous: ScrapedGoldSourcePrices?,
    ): ScrapedGoldSourcePrices {
        if (fresh.hasAnyPrice) return fresh
        if (previous != null && previous.hasAnyPrice) {
            return previous.copy(
                isLive = false,
                errorMessage = fresh.errorMessage ?: "تعذر التحديث اللحظي — عرض آخر سعر محفوظ",
            )
        }
        return fresh
    }

    private fun scrapeLocalGoldSource(
        source: GoldPriceSource,
        url: String,
        sellFirst: Boolean,
        nowMs: Long,
    ): ScrapedGoldSourcePrices {
        return try {
            val doc = Jsoup.connect(url)
                .userAgent(BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ar-EG,ar;q=0.9,en-US;q=0.8,en;q=0.7")
                .timeout(8_000)
                .followRedirects(true)
                .get()

            parseScrapedDocument(source = source, doc = doc, sellFirst = sellFirst, nowMs = nowMs)
        } catch (t: Throwable) {
            ScrapedGoldSourcePrices(
                source = source,
                fetchedAtMs = nowMs,
                isLive = false,
                errorMessage = t.message ?: "تعذر الاتصال بالمصدر",
            )
        }
    }

    internal fun parseScrapedDocument(
        source: GoldPriceSource,
        doc: Document,
        sellFirst: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): ScrapedGoldSourcePrices {
        val parsed = parseAllKaratsFromDoc(doc, sellFirst = sellFirst)
        val k24 = parsed["k24"]?.let { KaratPricePair(sellEgp = round2(it.first), buyEgp = round2(it.second)) }
        val k21 = parsed["k21"]?.let { KaratPricePair(sellEgp = round2(it.first), buyEgp = round2(it.second)) }
        val k18 = parsed["k18"]?.let { KaratPricePair(sellEgp = round2(it.first), buyEgp = round2(it.second)) }

        val tableOunce = parseOunceFromDoc(doc, sellFirst = sellFirst)
        val ounceSell = when {
            tableOunce != null -> round2(tableOunce.first)
            k24 != null -> round2(k24.sellEgp * OUNCE_GRAMS)
            else -> null
        }
        val ounceBuy = when {
            tableOunce != null -> round2(tableOunce.second)
            k24 != null -> round2(k24.buyEgp * OUNCE_GRAMS)
            else -> null
        }

        val hasAny = k24 != null || k21 != null || k18 != null
        return ScrapedGoldSourcePrices(
            source = source,
            k24 = k24,
            k21 = k21,
            k18 = k18,
            ounceSellEgp = ounceSell,
            ounceBuyEgp = ounceBuy,
            ounceCalculatedFrom24k = tableOunce == null,
            fetchedAtMs = nowMs,
            isLive = hasAny,
            errorMessage = if (hasAny) null else "لم يتم العثور على جدول الأسعار في الصفحة",
        )
    }

    internal fun parseAllKaratsFromDoc(
        doc: Document,
        sellFirst: Boolean = true,
    ): Map<String, Pair<Double, Double>> {
        val result = mutableMapOf<String, Pair<Double, Double>>()
        val regex = Regex("""[\d,]+(\.\d+)?""")

        doc.select("table tr, .price-box, .gold-item, div").forEach { el ->
            val text = el.text().replace("\\s+".toRegex(), " ").trim()
            if (text.length < 120) {
                val nums = regex.findAll(text)
                    .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
                    .filter { it > 100 }
                    .toList()

                if (nums.size >= 2) {
                    val pair = if (sellFirst) Pair(nums[0], nums[1]) else Pair(nums[1], nums[0])
                    when {
                        text.contains("24") && !result.containsKey("k24") -> result["k24"] = pair
                        text.contains("21") && !result.containsKey("k21") -> result["k21"] = pair
                        text.contains("18") && !result.containsKey("k18") -> result["k18"] = pair
                    }
                }
            }
        }
        return result
    }

    private fun parseOunceFromDoc(
        doc: Document,
        sellFirst: Boolean = true,
    ): Pair<Double, Double>? {
        val regex = Regex("""[\d,]+(\.\d+)?""")
        doc.select("table tr, .price-box, .gold-item, div").forEach { el ->
            val text = el.text().replace("\\s+".toRegex(), " ").trim()
            if (text.length < 120 &&
                (text.contains("أونصة") || text.contains("أوقية") || text.contains("الأونصة") || text.contains("ounce", ignoreCase = true))
            ) {
                val nums = regex.findAll(text)
                    .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
                    .filter { it > 50_000.0 }
                    .toList()
                if (nums.size >= 2) {
                    return if (sellFirst) Pair(nums[0], nums[1]) else Pair(nums[1], nums[0])
                } else if (nums.size == 1) {
                    return Pair(nums[0], nums[0])
                }
            }
        }
        return null
    }

    private fun fetchGoldPriceDevXauEgp(): Double? {
        val apiKey = BuildConfig.GOLDPRICE_DEV_API_KEY.trim()
        if (apiKey.isBlank() || apiKey == "YOUR_API_KEY_HERE") {
            return null
        }

        return runCatching {
            val req = Request.Builder()
                .url(GOLDPRICE_DEV_URL)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $apiKey")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string()?.trim() ?: return@use null
                parseGoldPriceDevResponse(body)
            }
        }.getOrNull()
    }

    internal fun parseGoldPriceDevResponse(body: String): Double? = runCatching {
        val parsed = Moshi.Builder().build().adapter(Any::class.java).fromJson(body) ?: return@runCatching null
        when (parsed) {
            is List<*> -> extractPriceFromAny(parsed.firstOrNull())
            is Map<*, *> -> extractPriceFromAny(parsed)
                ?: extractPriceFromAny(parsed["data"])
                ?: (parsed["prices"] as? List<*>)?.firstOrNull()?.let(::extractPriceFromAny)
                ?: (parsed["data"] as? List<*>)?.firstOrNull()?.let(::extractPriceFromAny)
            else -> null
        }
    }.getOrNull()

    private fun extractPriceFromAny(node: Any?): Double? {
        val map = node as? Map<*, *> ?: return null
        val candidateKeys = listOf("price", "spot", "mid", "ask", "bid", "value", "rate")
        for (key in candidateKeys) {
            val num = (map[key] as? Number)?.toDouble()
                ?: (map[key] as? String)?.toDoubleOrNull()
            if (num != null && num > 1_000.0) return num
        }
        return null
    }

    private fun fetchFxRates(): Pair<Double, Map<String, Double>>? {
        runCatching {
            val json = getJson("https://open.er-api.com/v6/latest/USD")
            val rates = json?.optJSONObject("rates")
            val usdToEgp = rates?.optDouble("EGP", 0.0) ?: 0.0
            if (usdToEgp > 1.0 && rates != null) {
                val map = buildCurrencyMap(usdToEgp) { code ->
                    rates.optDouble(code, 0.0)
                }
                return usdToEgp to map
            }
        }

        runCatching {
            val json = getJson("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json")
            val usd = json?.optJSONObject("usd")
            val usdToEgp = usd?.optDouble("egp", 0.0) ?: 0.0
            if (usdToEgp > 1.0 && usd != null) {
                val map = buildCurrencyMap(usdToEgp) { code ->
                    usd.optDouble(code.lowercase(), 0.0)
                }
                return usdToEgp to map
            }
        }
        return null
    }

    private fun buildCurrencyMap(
        usdToEgp: Double,
        rateInUsdLookup: (String) -> Double,
    ): Map<String, Double> {
        val codes = listOf("EUR", "SAR", "AED", "GBP", "KWD", "QAR")
        val map = mutableMapOf(
            "EGP" to 1.0,
            "USD" to round2(usdToEgp),
        )
        for (code in codes) {
            val r = rateInUsdLookup(code)
            if (r > 0.0) {
                map[code] = round2(usdToEgp / r)
            }
        }
        return map
    }

    private fun fetchGoldUsdPerOunceFallback(): Double? {
        runCatching {
            val json = getJson("https://api.gold-api.com/price/XAU")
            val price = json?.optDouble("price", 0.0) ?: 0.0
            if (price > 100.0) return price
        }

        runCatching {
            val json = getJson("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/xau.min.json")
            val xau = json?.optJSONObject("xau")
            val price = xau?.optDouble("usd", 0.0) ?: 0.0
            if (price > 100.0) return price
        }
        return null
    }

    private fun getJson(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            return JSONObject(body)
        }
    }

    companion object {
        const val OUNCE_GRAMS = 31.1035
        const val CACHE_TTL_MS = GoldCachePreferences.CACHE_TTL_MS

        private const val ISAGHA_URL = "https://market.isagha.com/prices"
        private const val GOLD_BULLION_URL = "https://goldbullioneg.com/"
        private const val EDAHAB_URL = "https://edahabapp.com/prices-dashboard"
        private const val GOLDPRICE_DEV_URL = "https://api.goldprice.dev/v1/prices?symbol=XAU-EGP-SPOT"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun buildGlobalSpot(
            ounceEgp: Double,
            fetchedAtMs: Long,
            fromGoldPriceDev: Boolean,
        ): GlobalGoldSpotPrices {
            val k24 = ounceEgp / OUNCE_GRAMS
            val k21 = k24 * (21.0 / 24.0)
            val k18 = k24 * (18.0 / 24.0)
            return GlobalGoldSpotPrices(
                ounceEgp = round2(ounceEgp),
                k24Egp = round2(k24),
                k21Egp = round2(k21),
                k18Egp = round2(k18),
                fetchedAtMs = fetchedAtMs,
                fromGoldPriceDev = fromGoldPriceDev,
            )
        }

        fun computeLocalPremiumInfo(
            snapshot: GoldMarketSnapshot?,
            selectedSource: GoldPriceSource,
            lastLocalSource: GoldPriceSource,
            isManualOverride: Boolean,
            manualPremiumPct: Double,
        ): LocalGoldPremiumInfo {
            val refSource = when {
                selectedSource.isLocalEgyptianSource -> selectedSource
                lastLocalSource.isLocalEgyptianSource -> lastLocalSource
                else -> GoldPriceSource.ISAGHA
            }

            val refLocalPrices = snapshot?.sources?.get(refSource)
                ?: GoldPriceSource.entries.filter { it.isLocalEgyptianSource }
                    .firstNotNullOfOrNull { src -> snapshot?.sources?.get(src)?.takeIf { it.k21 != null } }

            val local21k = refLocalPrices?.k21?.primaryEgp
                ?: refLocalPrices?.k24?.primaryEgp?.times(21.0 / 24.0)
            val global21k = snapshot?.globalSpot?.k21Egp

            val autoDiffEgp = if (local21k != null && global21k != null && global21k > 0.0) {
                round2(local21k - global21k)
            } else {
                0.0
            }
            val autoPremiumPct = if (local21k != null && global21k != null && global21k > 0.0) {
                round2(((local21k - global21k) / global21k) * 100.0)
            } else {
                0.0
            }

            val applied = if (isManualOverride) round2(manualPremiumPct) else autoPremiumPct

            return LocalGoldPremiumInfo(
                referenceLocalSource = refLocalPrices?.source ?: refSource,
                local21kEgp = local21k,
                global21kEgp = global21k,
                autoPremiumPercent = autoPremiumPct,
                autoDiffEgp = autoDiffEgp,
                appliedPremiumPercent = applied,
                isManualOverride = isManualOverride,
            )
        }

        fun resolveMarketRates(
            snapshot: GoldMarketSnapshot,
            selectedSource: GoldPriceSource,
            lastLocalSource: GoldPriceSource,
            isManualPremium: Boolean,
            manualPremiumPct: Double,
        ): MarketRates {
            val premiumInfo = computeLocalPremiumInfo(
                snapshot = snapshot,
                selectedSource = selectedSource,
                lastLocalSource = lastLocalSource,
                isManualOverride = isManualPremium,
                manualPremiumPct = manualPremiumPct,
            )

            val updatedIso = if (snapshot.lastUpdatedMs > 0L) {
                Instant.ofEpochMilli(snapshot.lastUpdatedMs).toString()
            } else {
                SeedData.INITIAL_MARKET_RATES.updatedAt
            }

            val globalSpot = snapshot.globalSpot
            val scraped = if (selectedSource.isLocalEgyptianSource) snapshot.sources[selectedSource] else null

            if (selectedSource.isLocalEgyptianSource && scraped != null && scraped.hasAnyPrice) {
                val g21 = scraped.k21?.primaryEgp
                    ?: scraped.k24?.primaryEgp?.times(21.0 / 24.0)
                    ?: scraped.k18?.primaryEgp?.times(21.0 / 18.0)
                    ?: SeedData.INITIAL_MARKET_RATES.gold21kEgp
                val g24 = scraped.k24?.primaryEgp ?: (g21 * (24.0 / 21.0))
                val g18 = scraped.k18?.primaryEgp ?: (g24 * (18.0 / 24.0))
                val pound = g21 * 8.0

                return MarketRates(
                    usdToEgp = snapshot.fxUsdToEgp,
                    currencies = snapshot.fxCurrencies.ifEmpty { SeedData.INITIAL_MARKET_RATES.currencies },
                    goldUsdPerOunce = snapshot.fxGoldUsdPerOunce,
                    gold24kEgp = round2(g24),
                    gold21kEgp = round2(g21),
                    gold18kEgp = round2(g18),
                    goldPoundEgp = round2(pound),
                    // Local scraped price already reflects Egyptian market pricing; keep 0 to avoid double-markup in PortfolioMath.
                    localGoldPremiumPct = 0.0,
                    updatedAt = updatedIso,
                    source = selectedSource.labelAr,
                    cached = snapshot.fromCache,
                )
            }

            // Global + Premium mode (or fallback if local source had no data)
            val base24 = globalSpot?.k24Egp ?: SeedData.INITIAL_MARKET_RATES.gold24kEgp
            val base21 = globalSpot?.k21Egp ?: SeedData.INITIAL_MARKET_RATES.gold21kEgp
            val base18 = globalSpot?.k18Egp ?: SeedData.INITIAL_MARKET_RATES.gold18kEgp
            val basePound = base21 * 8.0
            val sourceLabel = if (selectedSource == GoldPriceSource.GLOBAL_PLUS_PREMIUM) {
                val apiSuffix = if (globalSpot?.fromGoldPriceDev == true) "goldprice.dev" else "السعر العالمي الفوري"
                "${selectedSource.labelAr} ($apiSuffix)"
            } else {
                "${selectedSource.labelAr} (تقدير عالمي)"
            }

            return MarketRates(
                usdToEgp = snapshot.fxUsdToEgp,
                currencies = snapshot.fxCurrencies.ifEmpty { SeedData.INITIAL_MARKET_RATES.currencies },
                goldUsdPerOunce = snapshot.fxGoldUsdPerOunce,
                gold24kEgp = round2(base24),
                gold21kEgp = round2(base21),
                gold18kEgp = round2(base18),
                goldPoundEgp = round2(basePound),
                localGoldPremiumPct = premiumInfo.appliedPremiumPercent,
                updatedAt = updatedIso,
                source = sourceLabel,
                cached = snapshot.fromCache,
            )
        }

        private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    }
}
