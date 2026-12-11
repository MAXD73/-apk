package com.example.data

import android.content.Context
import com.example.model.GlobalGoldSpotPrices
import com.example.model.GoldMarketSnapshot
import com.example.model.GoldPriceSource
import com.example.model.KaratPricePair
import com.example.model.ScrapedGoldSourcePrices
import org.json.JSONObject

data class CachedGoldPreferencesState(
    val snapshot: GoldMarketSnapshot?,
    val selectedSource: GoldPriceSource,
    val lastLocalSource: GoldPriceSource,
    val isManualPremium: Boolean,
    val manualPremiumPct: Double,
)

class GoldCachePreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadState(): CachedGoldPreferencesState {
        val selectedSource = GoldPriceSource.fromWire(prefs.getString(KEY_SELECTED_SOURCE, null))
        val lastLocal = GoldPriceSource.fromWire(prefs.getString(KEY_LAST_LOCAL_SOURCE, null))
            .let { if (it.isLocalEgyptianSource) it else GoldPriceSource.ISAGHA }
        val isManual = prefs.getBoolean(KEY_IS_MANUAL_PREMIUM, false)
        val manualPct = prefs.getFloat(KEY_MANUAL_PREMIUM_PCT, 0f).toDouble()
        val snapshot = prefs.getString(KEY_SNAPSHOT_JSON, null)?.let(::deserializeSnapshot)

        return CachedGoldPreferencesState(
            snapshot = snapshot,
            selectedSource = selectedSource,
            lastLocalSource = lastLocal,
            isManualPremium = isManual,
            manualPremiumPct = manualPct,
        )
    }

    fun saveSnapshot(snapshot: GoldMarketSnapshot) {
        prefs.edit()
            .putString(KEY_SNAPSHOT_JSON, serializeSnapshot(snapshot))
            .apply()
    }

    fun saveSelectedSource(source: GoldPriceSource) {
        val editor = prefs.edit().putString(KEY_SELECTED_SOURCE, source.wireName)
        if (source.isLocalEgyptianSource) {
            editor.putString(KEY_LAST_LOCAL_SOURCE, source.wireName)
        }
        editor.apply()
    }

    fun savePremiumSettings(isManual: Boolean, manualPct: Double) {
        prefs.edit()
            .putBoolean(KEY_IS_MANUAL_PREMIUM, isManual)
            .putFloat(KEY_MANUAL_PREMIUM_PCT, manualPct.toFloat())
            .apply()
    }

    private fun serializeSnapshot(snapshot: GoldMarketSnapshot): String {
        val root = JSONObject()
        root.put("lastUpdatedMs", snapshot.lastUpdatedMs)
        root.put("fxUsdToEgp", snapshot.fxUsdToEgp)
        root.put("fxGoldUsdPerOunce", snapshot.fxGoldUsdPerOunce)

        val fxJson = JSONObject()
        snapshot.fxCurrencies.forEach { (code, rate) ->
            fxJson.put(code, rate)
        }
        root.put("fxCurrencies", fxJson)

        snapshot.globalSpot?.let { g ->
            val gJson = JSONObject()
            gJson.put("ounceEgp", g.ounceEgp)
            gJson.put("k24Egp", g.k24Egp)
            gJson.put("k21Egp", g.k21Egp)
            gJson.put("k18Egp", g.k18Egp)
            gJson.put("fetchedAtMs", g.fetchedAtMs)
            gJson.put("fromGoldPriceDev", g.fromGoldPriceDev)
            root.put("globalSpot", gJson)
        }

        val sourcesJson = JSONObject()
        snapshot.sources.forEach { (source, prices) ->
            val sJson = JSONObject()
            prices.k24?.let { sJson.put("k24", pairToJson(it)) }
            prices.k21?.let { sJson.put("k21", pairToJson(it)) }
            prices.k18?.let { sJson.put("k18", pairToJson(it)) }
            prices.ounceSellEgp?.let { sJson.put("ounceSellEgp", it) }
            prices.ounceBuyEgp?.let { sJson.put("ounceBuyEgp", it) }
            sJson.put("ounceCalculatedFrom24k", prices.ounceCalculatedFrom24k)
            sJson.put("fetchedAtMs", prices.fetchedAtMs)
            sJson.put("isLive", prices.isLive)
            prices.errorMessage?.let { sJson.put("errorMessage", it) }
            sourcesJson.put(source.wireName, sJson)
        }
        root.put("sources", sourcesJson)

        return root.toString()
    }

    private fun pairToJson(pair: KaratPricePair): JSONObject =
        JSONObject().apply {
            put("sellEgp", pair.sellEgp)
            put("buyEgp", pair.buyEgp)
        }

    private fun deserializeSnapshot(raw: String): GoldMarketSnapshot? = runCatching {
        val root = JSONObject(raw)
        val lastUpdatedMs = root.optLong("lastUpdatedMs", 0L)
        if (lastUpdatedMs <= 0L) return null

        val fxUsdToEgp = root.optDouble("fxUsdToEgp", SeedData.INITIAL_MARKET_RATES.usdToEgp)
        val fxGoldUsdPerOunce = root.optDouble("fxGoldUsdPerOunce", SeedData.INITIAL_MARKET_RATES.goldUsdPerOunce)

        val fxCurrencies = mutableMapOf<String, Double>()
        root.optJSONObject("fxCurrencies")?.let { fxJson ->
            val keys = fxJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = fxJson.optDouble(k, 0.0)
                if (v > 0.0) fxCurrencies[k] = v
            }
        }

        val globalSpot = root.optJSONObject("globalSpot")?.let { gJson ->
            val ounce = gJson.optDouble("ounceEgp", 0.0)
            if (ounce > 0.0) {
                GlobalGoldSpotPrices(
                    ounceEgp = ounce,
                    k24Egp = gJson.optDouble("k24Egp", ounce / MarketRatesRepository.OUNCE_GRAMS),
                    k21Egp = gJson.optDouble("k21Egp", (ounce / MarketRatesRepository.OUNCE_GRAMS) * (21.0 / 24.0)),
                    k18Egp = gJson.optDouble("k18Egp", (ounce / MarketRatesRepository.OUNCE_GRAMS) * (18.0 / 24.0)),
                    fetchedAtMs = gJson.optLong("fetchedAtMs", lastUpdatedMs),
                    fromGoldPriceDev = gJson.optBoolean("fromGoldPriceDev", false),
                )
            } else {
                null
            }
        }

        val sourcesMap = mutableMapOf<GoldPriceSource, ScrapedGoldSourcePrices>()
        root.optJSONObject("sources")?.let { sourcesJson ->
            GoldPriceSource.entries.filter { it.isLocalEgyptianSource }.forEach { src ->
                sourcesJson.optJSONObject(src.wireName)?.let { sJson ->
                    sourcesMap[src] = ScrapedGoldSourcePrices(
                        source = src,
                        k24 = sJson.optJSONObject("k24")?.let(::jsonToPair),
                        k21 = sJson.optJSONObject("k21")?.let(::jsonToPair),
                        k18 = sJson.optJSONObject("k18")?.let(::jsonToPair),
                        ounceSellEgp = if (sJson.has("ounceSellEgp")) sJson.optDouble("ounceSellEgp") else null,
                        ounceBuyEgp = if (sJson.has("ounceBuyEgp")) sJson.optDouble("ounceBuyEgp") else null,
                        ounceCalculatedFrom24k = sJson.optBoolean("ounceCalculatedFrom24k", true),
                        fetchedAtMs = sJson.optLong("fetchedAtMs", lastUpdatedMs),
                        isLive = sJson.optBoolean("isLive", false),
                        errorMessage = if (sJson.has("errorMessage")) sJson.optString("errorMessage") else null,
                    )
                }
            }
        }

        GoldMarketSnapshot(
            sources = sourcesMap,
            globalSpot = globalSpot,
            fxUsdToEgp = fxUsdToEgp,
            fxCurrencies = fxCurrencies.ifEmpty { SeedData.INITIAL_MARKET_RATES.currencies },
            fxGoldUsdPerOunce = fxGoldUsdPerOunce,
            lastUpdatedMs = lastUpdatedMs,
            fromCache = true,
        )
    }.getOrNull()

    private fun jsonToPair(obj: JSONObject): KaratPricePair? {
        val sell = obj.optDouble("sellEgp", 0.0)
        val buy = obj.optDouble("buyEgp", 0.0)
        return if (sell > 0.0 || buy > 0.0) KaratPricePair(sellEgp = sell, buyEgp = buy) else null
    }

    companion object {
        private const val PREFS_NAME = "khaznaty_gold_cache_prefs"
        private const val KEY_SNAPSHOT_JSON = "gold_market_snapshot_v1"
        private const val KEY_SELECTED_SOURCE = "selected_gold_source"
        private const val KEY_LAST_LOCAL_SOURCE = "last_local_gold_source"
        private const val KEY_IS_MANUAL_PREMIUM = "is_manual_premium"
        private const val KEY_MANUAL_PREMIUM_PCT = "manual_premium_pct"
        const val CACHE_TTL_MS = 10L * 60L * 1000L // 10 minutes
    }
}
