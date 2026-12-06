package com.bytecalc.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.BuildConfig
import com.bytecalc.app.data.Currency
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.CalcException
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.engine.Units
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ConverterScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    var catIdx by remember { mutableIntStateOf(0) }
    val cat = Units.categories[catIdx]
    var from by remember(catIdx) { mutableStateOf(cat.units[0]) }
    var to by remember(catIdx) { mutableStateOf(cat.units[minOf(1, cat.units.lastIndex)]) }
    var input by remember { mutableStateOf("1") }
    var unitMath by remember { mutableStateOf("") }

    ScreenScaffold("Unit converter", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(Units.categories.map { it.name }, cat.name, { n -> catIdx = Units.categories.indexOfFirst { it.name == n } })
            Field(input, { input = it }, "Value (expressions OK)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker("From", cat.units, from, { "${it.name} (${it.symbol})" }, { from = it }, Modifier.weight(1f))
                Text("⇄", color = Yellow, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 8.dp).clickable { val t = from; from = to; to = t })
                Picker("To", cat.units, to, { "${it.name} (${it.symbol})" }, { to = it }, Modifier.weight(1f))
            }
            val v = num(input)
            if (v != null) {
                val r = Units.convert(cat, v, from, to)
                BigResult("${Fmt.d(r, 12)} ${to.symbol}", "${Fmt.d(v)} ${from.symbol} =")
                PrimaryButton("Save to history") {
                    HistoryDb.get(ctx).add("${Fmt.d(v)} ${from.symbol} → ${to.symbol}", "${Fmt.d(r, 12)} ${to.symbol}", "Converter")
                }
                SectionTitle("All ${cat.name.lowercase()} units")
                ResultRows(cat.units.filter { it != from }.map { u -> u.name to "${Fmt.d(Units.convert(cat, v, from, u), 10)} ${u.symbol}" })
            }

            SectionTitle("Unit math")
            Text("Mix units in one sum, e.g. 5 km + 300 m, 2 h + 45 min in min, 1.5 GB - 300 MB", color = TextDim, fontSize = 13.sp)
            Field(unitMath, { unitMath = it }, "Expression", numeric = false)
            if (unitMath.isNotBlank()) {
                val res = try { Units.unitMath(unitMath) } catch (e: CalcException) { "⚠ ${e.message}" } catch (e: Exception) { "⚠ Invalid" }
                BigResult(res)
            }
        }
    }
}

@Composable
fun CurrencyScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val scope = rememberCoroutineScope()
    var rates by remember { mutableStateOf(if (BuildConfig.ONLINE) Currency.cached(store) else Currency.manual(store)) }
    var loading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var amount by remember { mutableStateOf("1") }
    var from by remember { mutableStateOf(store.prefs.getString("fx_from", "USD")!!) }
    var to by remember { mutableStateOf(store.prefs.getString("fx_to", "BDT")!!) }

    fun refresh() {
        if (!BuildConfig.ONLINE) return
        loading = true; msg = null
        scope.launch {
            val r = Currency.refresh(store)
            loading = false
            if (r != null) rates = r else msg = if (rates == null) "Couldn't download rates. Connect to the internet and try again." else "Offline — using saved rates."
        }
    }
    LaunchedEffect(Unit) {
        val stale = System.currentTimeMillis() - store.currencyTime > 12 * 3600_000L
        if (rates == null || stale) refresh()
    }

    ScreenScaffold("Currency", onMenu = onMenu, actions = {
        if (BuildConfig.ONLINE) IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, "Refresh", tint = if (loading) TextDim else Yellow) }
    }) { pad ->
        Page(pad) {
            val r = rates
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Yellow)
            ErrorText(msg)
            if (r == null) {
                if (BuildConfig.ONLINE) {
                    if (!loading) Text("No rates saved yet. Tap refresh while online; after that it works offline.", color = TextDim)
                } else {
                    Text("The Lite edition never uses the internet. Type the exchange rates you want to use below.", color = TextDim)
                    ManualRates(store) { rates = Currency.manual(store) }
                }
                return@Page
            }
            val codes = (Currency.names.keys.filter { it in r.rates } + r.rates.keys.filter { it !in Currency.names }.sorted())
            fun label(c: String) = Currency.names[c]?.let { "$c · $it" } ?: c
            Field(amount, { amount = it }, "Amount")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker("From", codes, from, ::label, { from = it; store.prefs.edit().putString("fx_from", it).apply() }, Modifier.weight(1f))
                Text("⇄", color = Yellow, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 8.dp).clickable {
                    val t = from; from = to; to = t
                    store.prefs.edit().putString("fx_from", from).putString("fx_to", to).apply()
                })
                Picker("To", codes, to, ::label, { to = it; store.prefs.edit().putString("fx_to", it).apply() }, Modifier.weight(1f))
            }
            val a = num(amount)
            if (a != null) {
                val res = Currency.convert(r, a, from, to)
                if (res != null) {
                    BigResult("${Fmt.format(java.math.BigDecimal(res).setScale(2, java.math.RoundingMode.HALF_UP), 2)} $to",
                        "1 $from = ${Fmt.d(Currency.convert(r, 1.0, from, to) ?: 0.0, 8)} $to")
                    PrimaryButton("Save to history") {
                        HistoryDb.get(ctx).add("${Fmt.d(a)} $from → $to", "${Fmt.d(res, 10)} $to", "Currency")
                    }
                    SectionTitle("Popular")
                    ResultRows(listOf("BDT", "USD", "EUR", "GBP", "INR", "SAR", "AED", "MYR").filter { it != from && it in r.rates }.map { c ->
                        c to Fmt.d(Currency.convert(r, a, from, c) ?: 0.0, 10)
                    })
                }
            }
            Text(
                (if (BuildConfig.ONLINE) "Rates updated " else "Your rates, saved ") +
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.fetchedAt)) +
                    (if (BuildConfig.ONLINE) ". Source: open.er-api.com (indicative mid-market rates, not bank rates)." else "."),
                color = TextDim, fontSize = 12.sp, textAlign = TextAlign.Start
            )
            if (!BuildConfig.ONLINE) ManualRates(store) { rates = Currency.manual(store) }
        }
    }
}

/** Lite edition: type "1 USD = ? BDT / EUR / …" yourself. */
@Composable
private fun ManualRates(store: Store, onSaved: () -> Unit) {
    val codes = listOf("BDT", "EUR", "GBP", "INR", "SAR", "AED", "MYR", "CAD", "AUD", "JPY")
    val saved = remember { store.manualRates.split(';').associate { it.substringBefore('=') to it.substringAfter('=', "") } }
    val fields = remember { mutableStateMapOf<String, String>().apply { codes.forEach { put(it, saved[it] ?: "") } } }
    SectionTitle("Your exchange rates (1 USD = …)")
    codes.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { c -> Field(fields[c] ?: "", { fields[c] = it }, c, Modifier.weight(1f)) }
        }
    }
    PrimaryButton("Save rates", Modifier.fillMaxWidth()) {
        store.manualRates = codes.mapNotNull { c -> num(fields[c] ?: "")?.takeIf { it > 0 }?.let { "$c=$it" } }.joinToString(";")
        store.manualRatesTime = System.currentTimeMillis()
        onSaved()
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
