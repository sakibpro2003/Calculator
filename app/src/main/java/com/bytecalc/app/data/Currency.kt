package com.bytecalc.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Exchange rates relative to USD. Fetched from a free, key-less API and cached for offline use. */
object Currency {
    private const val URL_LATEST = "https://open.er-api.com/v6/latest/USD"

    val names = mapOf(
        "BDT" to "Bangladeshi Taka", "USD" to "US Dollar", "EUR" to "Euro", "GBP" to "British Pound",
        "INR" to "Indian Rupee", "SAR" to "Saudi Riyal", "AED" to "UAE Dirham", "QAR" to "Qatari Riyal",
        "KWD" to "Kuwaiti Dinar", "OMR" to "Omani Rial", "MYR" to "Malaysian Ringgit", "SGD" to "Singapore Dollar",
        "JPY" to "Japanese Yen", "CNY" to "Chinese Yuan", "CAD" to "Canadian Dollar", "AUD" to "Australian Dollar",
        "CHF" to "Swiss Franc", "PKR" to "Pakistani Rupee", "NPR" to "Nepalese Rupee", "LKR" to "Sri Lankan Rupee",
        "THB" to "Thai Baht", "KRW" to "South Korean Won", "TRY" to "Turkish Lira", "RUB" to "Russian Ruble"
    )

    data class Rates(val rates: Map<String, Double>, val fetchedAt: Long)

    fun cached(store: Store): Rates? {
        val json = store.currencyJson ?: return null
        return runCatching { Rates(parse(json), store.currencyTime) }.getOrNull()
    }

    /** Lite edition: rates the user typed in (per 1 USD). */
    fun manual(store: Store): Rates? {
        val m = LinkedHashMap<String, Double>()
        m["USD"] = 1.0
        store.manualRates.split(';').forEach { p ->
            val k = p.substringBefore('=', "")
            val v = p.substringAfter('=', "").toDoubleOrNull()
            if (k.isNotEmpty() && v != null && v > 0) m[k] = v
        }
        return if (m.size > 1) Rates(m, store.manualRatesTime) else null
    }

    private fun parse(json: String): Map<String, Double> {
        val o = JSONObject(json).getJSONObject("rates")
        val m = LinkedHashMap<String, Double>()
        o.keys().forEach { k -> m[k] = o.getDouble(k) }
        return m
    }

    /** Downloads fresh rates. Returns null (and keeps the old cache) when offline. */
    suspend fun refresh(store: Store): Rates? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(URL_LATEST).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            val body = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            if (JSONObject(body).optString("result") != "success") error("bad response")
            val rates = parse(body)
            store.currencyJson = body
            store.currencyTime = System.currentTimeMillis()
            Rates(rates, store.currencyTime)
        }.getOrNull()
    }

    fun convert(r: Rates, amount: Double, from: String, to: String): Double? {
        val f = r.rates[from] ?: return null
        val t = r.rates[to] ?: return null
        return amount / f * t
    }
}
