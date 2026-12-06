package com.bytecalc.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.TextDim
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

private fun money(x: Double): String =
    if (x.isNaN() || x.isInfinite()) "—" else Fmt.format(BigDecimal(x).setScale(2, RoundingMode.HALF_UP), 2)

@Composable
fun FinanceScreen(onMenu: () -> Unit) {
    var tab by remember { mutableStateOf("EMI / Loan") }
    val tabs = listOf("EMI / Loan", "Interest", "Discount", "VAT / Tax", "Profit / Loss", "Split bill", "Percent")
    ScreenScaffold("Finance & everyday", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(tabs, tab, { tab = it })
            when (tab) {
                "EMI / Loan" -> Emi()
                "Interest" -> Interest()
                "Discount" -> Discount()
                "VAT / Tax" -> Vat()
                "Profit / Loss" -> Profit()
                "Split bill" -> Split()
                else -> PercentTools()
            }
        }
    }
}

@Composable
private fun SaveRow(expr: String, result: String) {
    val ctx = LocalContext.current
    PrimaryButton("Save to history") { HistoryDb.get(ctx).add(expr, result, "Finance") }
}

@Composable
private fun Emi() {
    var p by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var years by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("") }
    Field(p, { p = it }, "Loan amount")
    Field(rate, { rate = it }, "Interest rate (% per year)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(years, { years = it }, "Years", Modifier.weight(1f))
        Field(months, { months = it }, "+ Months", Modifier.weight(1f))
    }
    val P = num(p); val R = num(rate)
    val n = ((num(years) ?: 0.0) * 12 + (num(months) ?: 0.0)).toInt()
    if (P != null && R != null && n > 0) {
        val r = R / 12 / 100
        val emi = if (r == 0.0) P / n else P * r * (1 + r).pow(n) / ((1 + r).pow(n) - 1)
        val total = emi * n
        BigResult(money(emi), "Monthly EMI for $n months")
        ResultRows(listOf("Total payment" to money(total), "Total interest" to money(total - P), "Principal" to money(P),
            "Interest share" to "${Fmt.d((total - P) / total * 100, 4)} %"))
        SaveRow("EMI: ${money(P)} @ $R% × $n mo", money(emi))
        // first-year schedule
        SectionTitle("Schedule (first 12 months)")
        var bal = P
        val rows = (1..minOf(12, n)).map { m ->
            val interest = bal * r; val principal = emi - interest; bal -= principal
            "Month $m" to "P ${money(principal)} · I ${money(interest)} · Bal ${money(maxOf(bal, 0.0))}"
        }
        ResultRows(rows)
    }
}

@Composable
private fun Interest() {
    var p by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var t by remember { mutableStateOf("") }
    var freq by remember { mutableStateOf("Monthly") }
    Field(p, { p = it }, "Principal")
    Field(rate, { rate = it }, "Rate (% per year)")
    Field(t, { t = it }, "Time (years)")
    Text("Compounding", color = TextDim, fontSize = 13.sp)
    Chips(listOf("Yearly", "Half-yearly", "Quarterly", "Monthly", "Daily"), freq, { freq = it })
    val P = num(p); val R = num(rate); val T = num(t)
    if (P != null && R != null && T != null) {
        val si = P * R * T / 100
        val k = when (freq) { "Yearly" -> 1.0; "Half-yearly" -> 2.0; "Quarterly" -> 4.0; "Monthly" -> 12.0; else -> 365.0 }
        val ca = P * (1 + R / 100 / k).pow(k * T)
        ResultRows(listOf(
            "Simple interest" to money(si), "Simple total" to money(P + si),
            "Compound interest" to money(ca - P), "Compound total" to money(ca),
            "Effective annual rate" to "${Fmt.d(((1 + R / 100 / k).pow(k) - 1) * 100, 6)} %"
        ))
        SaveRow("Interest: ${money(P)} @ $R% × $T y ($freq)", "SI ${money(si)}, CI ${money(ca - P)}")
    }
}

@Composable
private fun Discount() {
    var price by remember { mutableStateOf("") }
    var d1 by remember { mutableStateOf("") }
    var d2 by remember { mutableStateOf("") }
    Field(price, { price = it }, "Original price")
    Field(d1, { d1 = it }, "Discount %")
    Field(d2, { d2 = it }, "Extra discount % (optional)")
    val P = num(price); val a = num(d1)
    if (P != null && a != null) {
        val b = num(d2) ?: 0.0
        val final = P * (1 - a / 100) * (1 - b / 100)
        BigResult(money(final), "You pay")
        ResultRows(listOf("You save" to money(P - final), "Total discount" to "${Fmt.d((1 - final / P) * 100, 6)} %"))
        SaveRow("${money(P)} − $a%" + (if (b != 0.0) " − $b%" else ""), money(final))
    }
}

@Composable
private fun Vat() {
    var amount by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("15") }
    var mode by remember { mutableStateOf("Add VAT") }
    Chips(listOf("Add VAT", "Remove VAT"), mode, { mode = it })
    Field(amount, { amount = it }, if (mode == "Add VAT") "Price without VAT" else "Price including VAT")
    Field(rate, { rate = it }, "VAT / tax rate %")
    val A = num(amount); val R = num(rate)
    if (A != null && R != null) {
        if (mode == "Add VAT") {
            val vat = A * R / 100
            BigResult(money(A + vat), "Total with VAT")
            ResultRows(listOf("VAT amount" to money(vat), "Net price" to money(A)))
            SaveRow("${money(A)} + $R% VAT", money(A + vat))
        } else {
            val net = A / (1 + R / 100)
            BigResult(money(net), "Price without VAT")
            ResultRows(listOf("VAT included" to money(A - net), "Gross price" to money(A)))
            SaveRow("${money(A)} incl. $R% VAT → net", money(net))
        }
    }
}

@Composable
private fun Profit() {
    var cost by remember { mutableStateOf("") }
    var sell by remember { mutableStateOf("") }
    Field(cost, { cost = it }, "Cost price")
    Field(sell, { sell = it }, "Selling price")
    val C = num(cost); val S = num(sell)
    if (C != null && S != null && C != 0.0) {
        val diff = S - C
        BigResult((if (diff >= 0) "Profit " else "Loss ") + money(kotlin.math.abs(diff)), "${Fmt.d(kotlin.math.abs(diff) / C * 100, 6)} % of cost")
        ResultRows(listOf("Margin (on selling price)" to if (S != 0.0) "${Fmt.d(diff / S * 100, 6)} %" else "—", "Markup (on cost)" to "${Fmt.d(diff / C * 100, 6)} %"))
        SaveRow("Cost ${money(C)}, sell ${money(S)}", (if (diff >= 0) "Profit " else "Loss ") + money(kotlin.math.abs(diff)))
    }
}

@Composable
private fun Split() {
    var bill by remember { mutableStateOf("") }
    var tip by remember { mutableStateOf("0") }
    var people by remember { mutableStateOf("2") }
    Field(bill, { bill = it }, "Bill amount")
    Field(tip, { tip = it }, "Tip / service charge %")
    Field(people, { people = it }, "Number of people")
    val B = num(bill); val T = num(tip) ?: 0.0; val N = num(people)
    if (B != null && N != null && N >= 1) {
        val total = B * (1 + T / 100)
        BigResult(money(total / N), "Each person pays")
        ResultRows(listOf("Total with tip" to money(total), "Tip" to money(total - B)))
        SaveRow("Split ${money(B)} + $T% / ${N.toInt()}", money(total / N))
    }
}

@Composable
private fun PercentTools() {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    Field(a, { a = it }, "A")
    Field(b, { b = it }, "B")
    val A = num(a); val B = num(b)
    if (A != null && B != null) {
        ResultRows(listOf(
            "A% of B" to Fmt.d(A / 100 * B),
            "A is what % of B" to if (B != 0.0) "${Fmt.d(A / B * 100)} %" else "—",
            "Change A → B" to if (A != 0.0) "${Fmt.d((B - A) / A * 100)} %" else "—",
            "B + A%" to Fmt.d(B * (1 + A / 100)),
            "B − A%" to Fmt.d(B * (1 - A / 100))
        ))
    }
}
