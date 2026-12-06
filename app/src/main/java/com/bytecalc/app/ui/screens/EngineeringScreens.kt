package com.bytecalc.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.engine.*
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*

private inline fun safeRows(block: () -> List<Pair<String, String>>): Pair<List<Pair<String, String>>, String?> =
    try { block() to null } catch (e: CalcException) { emptyList<Pair<String, String>>() to e.message } catch (e: Exception) { emptyList<Pair<String, String>>() to "Invalid input" }

// ============================================================ Developer tools

@Composable
fun DevToolsScreen(onMenu: () -> Unit) {
    var tab by remember { mutableStateOf("Subnet") }
    ScreenScaffold("Developer tools", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Subnet", "Unix time", "Color", "Download", "Text ⇄ codes", "Hash", "IEEE 754"), tab, { tab = it })
            when (tab) {
                "Subnet" -> {
                    var ip by remember { mutableStateOf("192.168.1.10/24") }
                    Field(ip, { ip = it }, "IP/prefix or IP mask", numeric = false)
                    val (rows, err) = safeRows { DevTools.subnet(ip) }
                    ErrorText(err); ResultRows(rows, mono = true)
                }
                "Unix time" -> {
                    var ts by remember { mutableStateOf(DevTools.now()) }
                    var dt by remember { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field(ts, { ts = it }, "Unix timestamp (s or ms)", Modifier.weight(1f))
                        TextButton(onClick = { ts = DevTools.now() }) { Text("Now", color = Yellow) }
                    }
                    val (r1, e1) = safeRows { DevTools.fromUnix(ts) }
                    ErrorText(e1); ResultRows(r1, mono = true)
                    SectionTitle("Date → timestamp")
                    Field(dt, { dt = it }, "yyyy-MM-dd HH:mm:ss (local)", numeric = false)
                    if (dt.isNotBlank()) { val (r2, e2) = safeRows { DevTools.toUnix(dt) }; ErrorText(e2); ResultRows(r2, mono = true) }
                }
                "Color" -> {
                    var c by remember { mutableStateOf("#FFD60A") }
                    Field(c, { c = it }, "HEX, R G B, or hsl(h, s, l)", numeric = false)
                    val rgb = runCatching { DevTools.parseColor(c) }
                    rgb.getOrNull()?.let { v ->
                        Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(16.dp)).background(Color(v.r, v.g, v.b)))
                        ResultRows(DevTools.colorInfo(v), mono = true)
                    }
                    ErrorText(rgb.exceptionOrNull()?.message)
                }
                "Download" -> {
                    var size by remember { mutableStateOf("") }
                    var sUnit by remember { mutableStateOf("GB") }
                    var speed by remember { mutableStateOf("") }
                    var spUnit by remember { mutableStateOf("Mbps") }
                    Field(size, { size = it }, "File size")
                    Chips(listOf("KB", "MB", "GB", "TB", "MiB", "GiB"), sUnit, { sUnit = it })
                    Field(speed, { speed = it }, "Connection speed")
                    Chips(listOf("Kbps", "Mbps", "Gbps", "KB/s", "MB/s"), spUnit, { spUnit = it })
                    val s = num(size); val sp = num(speed)
                    if (s != null && sp != null) {
                        val bytes = s * when (sUnit) { "KB" -> 1e3; "MB" -> 1e6; "GB" -> 1e9; "TB" -> 1e12; "MiB" -> 1048576.0; else -> 1073741824.0 }
                        val bps = sp * when (spUnit) { "Kbps" -> 1e3; "Mbps" -> 1e6; "Gbps" -> 1e9; "KB/s" -> 8e3; else -> 8e6 }
                        val t = runCatching { DevTools.downloadTime(bytes, bps) }.getOrElse { it.message ?: "" }
                        BigResult(t, "Ideal time at full speed")
                    }
                }
                "Text ⇄ codes" -> {
                    var text by remember { mutableStateOf("Hello") }
                    var codes by remember { mutableStateOf("") }
                    Field(text, { text = it }, "Text", numeric = false)
                    ResultRows(DevTools.textToCodes(text), mono = true)
                    SectionTitle("Codes → text")
                    Field(codes, { codes = it }, "Hex, binary or decimal bytes", numeric = false)
                    if (codes.isNotBlank()) {
                        val r = runCatching { DevTools.codesToText(codes) }
                        BigResult(r.getOrElse { "⚠ " + (it.message ?: "Invalid") })
                    }
                }
                "Hash" -> {
                    var text by remember { mutableStateOf("") }
                    Field(text, { text = it }, "Text to hash", numeric = false, singleLine = false, minLines = 2)
                    ResultRows(DevTools.hashes(text), mono = true)
                    Text("Long-press a value to copy it.", color = TextDim, fontSize = 12.sp)
                }
                else -> {
                    var dec by remember { mutableStateOf("0.1") }
                    var hex by remember { mutableStateOf("") }
                    Field(dec, { dec = it }, "Decimal number", numeric = false)
                    val (r1, e1) = safeRows { DevTools.ieeeFromDecimal(dec) }
                    ErrorText(e1); ResultRows(r1, mono = true)
                    SectionTitle("Hex → value")
                    Field(hex, { hex = it }, "3DCCCCCD or 3FB999999999999A", numeric = false)
                    if (hex.isNotBlank()) { val (r2, e2) = safeRows { DevTools.ieeeFromHex(hex) }; ErrorText(e2); ResultRows(r2, mono = true) }
                }
            }
        }
    }
}

// ============================================================ Logic

@Composable
fun LogicScreen(onMenu: () -> Unit) {
    var tab by remember { mutableStateOf("Expression") }
    ScreenScaffold("Logic & K-map", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Expression", "Minterms (K-map)"), tab, { tab = it })
            if (tab == "Expression") {
                var e by remember { mutableStateOf("A'B + AB' + AB") }
                Field(e, { e = it }, "Boolean expression", numeric = false)
                Text("Use A–Z, ' or NOT, AND (or juxtaposition), OR (+), XOR (^), NAND, NOR, XNOR", color = TextDim, fontSize = 12.sp)
                val t = runCatching { Logic.truthTable(e) }
                t.exceptionOrNull()?.let { ErrorText(it.message ?: "Invalid") }
                t.getOrNull()?.let { table ->
                    BigResult(runCatching { Logic.simplify(e) }.getOrElse { "—" }, "Simplified (sum of products)")
                    ResultRows(listOf("Minterms Σm" to table.minterms.joinToString(", ").ifEmpty { "none" }))
                    if (table.vars.size in 2..6) {
                        val g = runCatching { Logic.groups(table.vars.size, table.minterms, names = table.vars) }.getOrDefault(emptyList())
                        KMapView(table.vars, table.minterms.toSet(), emptySet(), g)
                    }
                    TruthTable(table)
                }
            } else {
                var n by remember { mutableStateOf("4") }
                var mins by remember { mutableStateOf("0, 1, 2, 5, 6, 7, 8, 9, 10, 14") }
                var dcs by remember { mutableStateOf("") }
                Chips(listOf("2", "3", "4", "5", "6"), n, { n = it })
                Field(mins, { mins = it }, "Minterms", numeric = false)
                Field(dcs, { dcs = it }, "Don't cares (optional)", numeric = false)
                val parsed = runCatching {
                    fun parse(s: String) = s.split(Regex("[,\\s]+")).filter { it.isNotBlank() }.map { it.toInt() }
                    Triple(n.toInt(), parse(mins), parse(dcs))
                }
                val res = parsed.mapCatching { (nv, m, d) -> Logic.groups(nv, m, d) }
                res.getOrNull()?.let { g ->
                    val nv = n.toInt()
                    BigResult(if (g.isEmpty()) "0" else g.joinToString(" + ") { it.term }, "Minimal SOP (variables ${('A'..'Z').take(nv).joinToString("")})")
                    parsed.getOrNull()?.let { (_, m, d) -> KMapView(('A'..'Z').take(nv), m.toSet(), d.toSet(), g) }
                }
                res.exceptionOrNull()?.let { ErrorText(it.message ?: "Check the minterms") }
            }
        }
    }
}

private val groupColors = listOf(
    Color(0xFFFFD60A), Color(0xFF4FC3F7), Color(0xFFFF8A80), Color(0xFF81C784),
    Color(0xFFBA68C8), Color(0xFFFFB74D), Color(0xFF4DB6AC), Color(0xFFF06292)
)

/** Karnaugh map: Gray-code grid, 1 / X / 0 in each square, coloured by the group that covers it. */
@Composable
private fun KMapView(names: List<Char>, minterms: Set<Int>, dontCares: Set<Int>, groups: List<Logic.Group>) {
    val layout = runCatching { Logic.kmapLayout(names) }.getOrNull() ?: return
    SectionTitle("K-map")
    layout.grids.forEach { grid ->
        Panel {
            if (grid.title.isNotEmpty()) Text(grid.title, color = Yellow, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row {
                        Box(Modifier.size(width = 52.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                            Text("${layout.rowVars}╲${layout.colVars}", color = TextDim, fontSize = 11.sp, maxLines = 1)
                        }
                        grid.colLabels.forEach { l ->
                            Box(Modifier.size(width = 52.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                                Text(l, color = Yellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            }
                        }
                    }
                    grid.cells.forEachIndexed { r, row ->
                        Row {
                            Box(Modifier.size(width = 52.dp, height = 52.dp), contentAlignment = Alignment.Center) {
                                Text(grid.rowLabels[r], color = Yellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            }
                            row.forEach { m ->
                                val gi = groups.indexOfFirst { m in it.cells }
                                val v = if (m in minterms) "1" else if (m in dontCares) "X" else "0"
                                val shape = RoundedCornerShape(8.dp)
                                var cell = Modifier.size(52.dp).padding(2.dp).clip(shape)
                                    .background(if (gi >= 0) groupColors[gi % groupColors.size].copy(alpha = 0.28f) else KeyGrey)
                                if (gi >= 0) cell = cell.border(1.5.dp, groupColors[gi % groupColors.size], shape)
                                Box(cell, contentAlignment = Alignment.Center) {
                                    Text(v, color = if (v == "1") Yellow else if (v == "X") Color.White else TextDim, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Text("$m", color = TextDim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (groups.isNotEmpty()) {
        Panel {
            Text("Groups", color = TextDim, fontSize = 13.sp)
            groups.forEachIndexed { i, g ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(groupColors[i % groupColors.size]))
                    Text(g.term, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp).width(90.dp))
                    Text("m(" + g.cells.joinToString(", ") + ")", color = TextDim, fontSize = 13.sp)
                }
            }
            Text("1 = minterm · X = don't care · numbers are minterm indexes. Groups may wrap around the edges.", color = TextDim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TruthTable(t: Logic.Table) {
    Panel {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column {
                Row {
                    t.vars.forEach { Cell(it.toString(), Yellow) }
                    Cell("F", Yellow)
                }
                t.rows.take(256).forEach { (vals, out) ->
                    Row {
                        vals.forEach { Cell(if (it) "1" else "0", Color.White) }
                        Cell(if (out) "1" else "0", if (out) Yellow else TextDim)
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(s: String, c: Color) {
    Text(s, color = c, fontFamily = FontFamily.Monospace, fontSize = 15.sp, modifier = Modifier.width(34.dp).padding(vertical = 2.dp))
}

// ============================================================ Constants & formulas

private data class Const(val name: String, val symbol: String, val value: String, val unit: String)

private val CONSTANTS = listOf(
    Const("Speed of light", "c", "299792458", "m/s"),
    Const("Planck constant", "h", "6.62607015E-34", "J·s"),
    Const("Reduced Planck", "ħ", "1.054571817E-34", "J·s"),
    Const("Gravitational constant", "G", "6.67430E-11", "m³/kg·s²"),
    Const("Standard gravity", "g", "9.80665", "m/s²"),
    Const("Elementary charge", "e", "1.602176634E-19", "C"),
    Const("Electron mass", "mₑ", "9.1093837015E-31", "kg"),
    Const("Proton mass", "mₚ", "1.67262192369E-27", "kg"),
    Const("Neutron mass", "mₙ", "1.67492749804E-27", "kg"),
    Const("Avogadro constant", "Nₐ", "6.02214076E23", "1/mol"),
    Const("Boltzmann constant", "k", "1.380649E-23", "J/K"),
    Const("Gas constant", "R", "8.314462618", "J/mol·K"),
    Const("Vacuum permittivity", "ε₀", "8.8541878128E-12", "F/m"),
    Const("Vacuum permeability", "μ₀", "1.25663706212E-6", "N/A²"),
    Const("Coulomb constant", "kₑ", "8.9875517923E9", "N·m²/C²"),
    Const("Faraday constant", "F", "96485.33212", "C/mol"),
    Const("Stefan–Boltzmann", "σ", "5.670374419E-8", "W/m²·K⁴"),
    Const("Atomic mass unit", "u", "1.66053906660E-27", "kg"),
    Const("Standard atmosphere", "atm", "101325", "Pa"),
    Const("Absolute zero", "0 K", "-273.15", "°C"),
    Const("Pi", "π", "3.14159265358979", ""),
    Const("Euler's number", "e", "2.71828182845905", ""),
    Const("Golden ratio", "φ", "1.61803398874989", "")
)

@Composable
fun ConstantsScreen(onMenu: () -> Unit, toCalc: () -> Unit) {
    var tab by remember { mutableStateOf("Constants") }
    ScreenScaffold("Constants & formulas", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Constants", "Ohm's law", "Resistors", "Kinematics"), tab, { tab = it })
            when (tab) {
                "Constants" -> {
                    Text("Tap a constant to send it to the calculator.", color = TextDim, fontSize = 13.sp)
                    CONSTANTS.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KeyGrey)
                                .clickable { Bus.insert = c.value; toCalc() }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(c.symbol, color = Yellow, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name)
                                Text("${c.value.replace("E", " × 10^")} ${c.unit}", color = TextDim, fontSize = 13.sp)
                            }
                        }
                    }
                }
                "Ohm's law" -> OhmsLaw()
                "Resistors" -> Resistors()
                else -> Kinematics()
            }
        }
    }
}

@Composable
private fun OhmsLaw() {
    var v by remember { mutableStateOf("") }
    var i by remember { mutableStateOf("") }
    var r by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    Text("Fill in any two values. V = I·R, P = V·I", color = TextDim, fontSize = 13.sp)
    Field(v, { v = it }, "Voltage V (volts)")
    Field(i, { i = it }, "Current I (amps)")
    Field(r, { r = it }, "Resistance R (ohms)")
    Field(p, { p = it }, "Power P (watts)")
    val V = num(v); val I = num(i); val R = num(r); val P = num(p)
    val res: List<Double>? = when {
        V != null && I != null -> listOf(V, I, V / I, V * I)
        V != null && R != null -> listOf(V, V / R, R, V * V / R)
        V != null && P != null -> listOf(V, P / V, V * V / P, P)
        I != null && R != null -> listOf(I * R, I, R, I * I * R)
        I != null && P != null -> listOf(P / I, I, P / (I * I), P)
        R != null && P != null -> listOf(kotlin.math.sqrt(P * R), kotlin.math.sqrt(P / R), R, P)
        else -> null
    }
    res?.let { ResultRows(listOf("Voltage" to "${Fmt.d(it[0])} V", "Current" to "${Fmt.d(it[1])} A", "Resistance" to "${Fmt.d(it[2])} Ω", "Power" to "${Fmt.d(it[3])} W")) }
}

@Composable
private fun Resistors() {
    var list by remember { mutableStateOf("100, 220, 470") }
    Field(list, { list = it }, "Resistances (Ω), comma separated", numeric = false)
    val rs = list.split(Regex("[,\\s]+")).mapNotNull { num(it) }.filter { it > 0 }
    if (rs.isNotEmpty()) ResultRows(listOf(
        "Series" to "${Fmt.d(rs.sum())} Ω",
        "Parallel" to "${Fmt.d(1 / rs.sumOf { 1 / it })} Ω",
        "Capacitors in series" to "${Fmt.d(1 / rs.sumOf { 1 / it })} (same units)",
        "Capacitors in parallel" to "${Fmt.d(rs.sum())} (same units)"
    ))
}

@Composable
private fun Kinematics() {
    var u by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var t by remember { mutableStateOf("") }
    Text("Constant acceleration: v = u + at, s = ut + ½at²", color = TextDim, fontSize = 13.sp)
    Field(u, { u = it }, "Initial velocity u (m/s)")
    Field(a, { a = it }, "Acceleration a (m/s²)")
    Field(t, { t = it }, "Time t (s)")
    val U = num(u); val A = num(a); val T = num(t)
    if (U != null && A != null && T != null) {
        val v = U + A * T; val s = U * T + 0.5 * A * T * T
        ResultRows(listOf("Final velocity v" to "${Fmt.d(v)} m/s", "Distance s" to "${Fmt.d(s)} m", "Average velocity" to "${Fmt.d((U + v) / 2)} m/s"))
    }
}
