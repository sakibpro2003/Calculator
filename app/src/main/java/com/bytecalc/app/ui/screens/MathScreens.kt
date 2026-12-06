package com.bytecalc.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.engine.*
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.TextDim

// ============================================================ Equations

@Composable
fun EquationScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf("Quadratic") }
    val coef = remember { mutableStateListOf(*Array(12) { "" }) }
    var out by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    ScreenScaffold("Equation solver", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Linear", "Quadratic", "Cubic", "2 unknowns", "3 unknowns"), kind, { kind = it; out = emptyList(); err = null })
            val (formula, names) = when (kind) {
                "Linear" -> "ax + b = 0" to listOf("a", "b")
                "Quadratic" -> "ax² + bx + c = 0" to listOf("a", "b", "c")
                "Cubic" -> "ax³ + bx² + cx + d = 0" to listOf("a", "b", "c", "d")
                "2 unknowns" -> "a₁x + b₁y = c₁\na₂x + b₂y = c₂" to listOf("a₁", "b₁", "c₁", "a₂", "b₂", "c₂")
                else -> "a₁x + b₁y + c₁z = d₁ (rows 1–3)" to listOf("a₁", "b₁", "c₁", "d₁", "a₂", "b₂", "c₂", "d₂", "a₃", "b₃", "c₃", "d₃")
            }
            Text(formula, color = TextDim, fontSize = 15.sp)
            val perRow = when (kind) { "2 unknowns" -> 3; "3 unknowns" -> 4; else -> names.size }
            names.chunked(perRow).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { c, n ->
                        val i = r * perRow + c
                        Field(coef[i], { coef[i] = it }, n, Modifier.weight(1f))
                    }
                }
            }
            PrimaryButton("Solve", Modifier.fillMaxWidth()) {
                try {
                    val v = names.indices.map { num(coef[it]) ?: throw CalcException("Fill in ${names[it]}") }
                    out = when (kind) {
                        "Linear", "Quadratic", "Cubic" -> {
                            val roots = Poly.roots(v.toDoubleArray())
                            val rows = roots.mapIndexed { i, z -> "x${i + 1}" to z.text() }.toMutableList()
                            if (kind == "Quadratic") {
                                val d = v[1] * v[1] - 4 * v[0] * v[2]
                                rows += "Discriminant" to Fmt.d(d)
                                rows += "Vertex" to "(${Fmt.d(-v[1] / (2 * v[0]))}, ${Fmt.d(v[2] - v[1] * v[1] / (4 * v[0]))})"
                            }
                            rows
                        }
                        "2 unknowns" -> {
                            val s = MatrixMath.solve(arrayOf(doubleArrayOf(v[0], v[1]), doubleArrayOf(v[3], v[4])), doubleArrayOf(v[2], v[5]))
                            listOf("x" to Fmt.d(s[0]), "y" to Fmt.d(s[1]))
                        }
                        else -> {
                            val a = Array(3) { r -> DoubleArray(3) { c -> v[r * 4 + c] } }
                            val s = MatrixMath.solve(a, DoubleArray(3) { v[it * 4 + 3] })
                            listOf("x" to Fmt.d(s[0]), "y" to Fmt.d(s[1]), "z" to Fmt.d(s[2]))
                        }
                    }
                    err = null
                    HistoryDb.get(ctx).add("$kind: " + names.indices.joinToString(", ") { "${names[it]}=${coef[it]}" },
                        out.joinToString("; ") { "${it.first} = ${it.second}" }, "Equation")
                } catch (e: CalcException) { err = e.message; out = emptyList() }
            }
            ErrorText(err)
            ResultRows(out)
        }
    }
}

// ============================================================ Matrices

@Composable
private fun MatrixEditor(name: String, l: MutableList<String>, r: Int, c: Int, setR: (Int) -> Unit, setC: (Int) -> Unit) {
    SectionTitle("Matrix $name  ($r × $c)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chips(listOf("1", "2", "3", "4"), r.toString(), { setR(it.toInt()) }, Modifier.weight(1f))
        Text("×", color = TextDim)
        Chips(listOf("1", "2", "3", "4"), c.toString(), { setC(it.toInt()) }, Modifier.weight(1f))
    }
    for (i in 0 until r) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (j in 0 until c) Field(l[i * 4 + j], { l[i * 4 + j] = it }, "", Modifier.weight(1f))
    }
}


@Composable
fun MatrixScreen(onMenu: () -> Unit) {
    var rowsA by remember { mutableIntStateOf(3) }
    var colsA by remember { mutableIntStateOf(3) }
    var rowsB by remember { mutableIntStateOf(3) }
    var colsB by remember { mutableIntStateOf(3) }
    val a = remember { mutableStateListOf(*Array(16) { "" }) }
    val b = remember { mutableStateListOf(*Array(16) { "" }) }
    var result by remember { mutableStateOf<Array<DoubleArray>?>(null) }
    var scalar by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    fun read(l: List<String>, r: Int, c: Int) = Array(r) { i -> DoubleArray(c) { j -> num(l[i * 4 + j]) ?: 0.0 } }

    ScreenScaffold("Matrices", onMenu = onMenu) { pad ->
        Page(pad) {
            MatrixEditor("A", a, rowsA, colsA, { rowsA = it }, { colsA = it })
            MatrixEditor("B", b, rowsB, colsB, { rowsB = it }, { colsB = it })

            fun exec(op: () -> Unit) { try { result = null; scalar = null; op(); err = null } catch (e: CalcException) { err = e.message } }
            val ops = listOf(
                "A + B" to { exec { result = MatrixMath.add(read(a, rowsA, colsA), read(b, rowsB, colsB)) } },
                "A − B" to { exec { result = MatrixMath.add(read(a, rowsA, colsA), read(b, rowsB, colsB), -1.0) } },
                "A × B" to { exec { result = MatrixMath.mul(read(a, rowsA, colsA), read(b, rowsB, colsB)) } },
                "det A" to { exec { scalar = Fmt.d(MatrixMath.det(read(a, rowsA, colsA))) } },
                "A⁻¹" to { exec { result = MatrixMath.inverse(read(a, rowsA, colsA)) } },
                "Aᵀ" to { exec { result = MatrixMath.transpose(read(a, rowsA, colsA)) } },
                "det B" to { exec { scalar = Fmt.d(MatrixMath.det(read(b, rowsB, colsB))) } },
                "B⁻¹" to { exec { result = MatrixMath.inverse(read(b, rowsB, colsB)) } }
            )
            ops.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (label, f) -> PrimaryButton(label, Modifier.weight(1f)) { f() } }
                }
            }
            ErrorText(err)
            scalar?.let { BigResult(it) }
            result?.let { m ->
                Panel {
                    m.forEach { row ->
                        Text(row.joinToString("   ") { Fmt.d(Complex.clean(it), 8).padStart(10) }, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

// ============================================================ Complex numbers

@Composable
fun ComplexScreen(onMenu: () -> Unit) {
    var ar by remember { mutableStateOf("3") }
    var ai by remember { mutableStateOf("4") }
    var br by remember { mutableStateOf("1") }
    var bi by remember { mutableStateOf("-2") }
    var polarIn by remember { mutableStateOf(false) }

    ScreenScaffold("Complex numbers", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Rectangular a + bi", "Polar r ∠ θ°"), if (polarIn) "Polar r ∠ θ°" else "Rectangular a + bi", { polarIn = it.startsWith("Polar") })
            val l1 = if (polarIn) "r" else "Re"; val l2 = if (polarIn) "θ (degrees)" else "Im"
            SectionTitle("z₁")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(ar, { ar = it }, l1, Modifier.weight(1f)); Field(ai, { ai = it }, l2, Modifier.weight(1f)) }
            SectionTitle("z₂")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(br, { br = it }, l1, Modifier.weight(1f)); Field(bi, { bi = it }, l2, Modifier.weight(1f)) }

            fun make(x: Double, y: Double) = if (polarIn) Complex.polar(x, Math.toRadians(y)) else Complex(x, y)
            val x1 = num(ar); val y1 = num(ai); val x2 = num(br); val y2 = num(bi)
            if (x1 != null && y1 != null && x2 != null && y2 != null) {
                val z1 = make(x1, y1); val z2 = make(x2, y2)
                fun safe(f: () -> Complex) = try { f().text() } catch (e: CalcException) { e.message ?: "—" }
                ResultRows(listOf(
                    "z₁" to z1.text(), "z₂" to z2.text(),
                    "z₁ + z₂" to safe { z1 + z2 }, "z₁ − z₂" to safe { z1 - z2 },
                    "z₁ × z₂" to safe { z1 * z2 }, "z₁ ÷ z₂" to safe { z1 / z2 },
                    "|z₁|" to Fmt.d(z1.abs), "arg z₁" to Fmt.d(Math.toDegrees(z1.arg)) + "°",
                    "z₁ polar" to z1.polarText(), "z₂ polar" to z2.polarText(),
                    "conj z₁" to z1.conj().text(), "z₁²" to z1.pow(2.0).text(), "√z₁" to z1.sqrt().text(),
                    "1 / z₁" to safe { Complex(1.0, 0.0) / z1 }
                ))
            }
        }
    }
}

// ============================================================ Statistics

@Composable
fun StatsScreen(onMenu: () -> Unit) {
    var kind by remember { mutableStateOf("One variable") }
    var data by remember { mutableStateOf("") }
    var xs by remember { mutableStateOf("") }
    var ys by remember { mutableStateOf("") }

    ScreenScaffold("Statistics", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("One variable", "Regression (x, y)"), kind, { kind = it })
            if (kind == "One variable") {
                Field(data, { data = it }, "Numbers (comma or space separated)", numeric = false, singleLine = false, minLines = 3)
            } else {
                Field(xs, { xs = it }, "x values", numeric = false, singleLine = false, minLines = 2)
                Field(ys, { ys = it }, "y values", numeric = false, singleLine = false, minLines = 2)
            }
            val res: Pair<StatsResult?, String?> = try {
                if (kind == "One variable") (if (data.isBlank()) null else Stats.describe(Stats.parseList(data))) to null
                else (if (xs.isBlank() || ys.isBlank()) null else Stats.regression(Stats.parseList(xs), Stats.parseList(ys))) to null
            } catch (e: CalcException) { null to e.message } catch (e: Exception) { null to "Check your numbers" }
            ErrorText(res.second)
            res.first?.let { ResultRows(it.lines) }
        }
    }
}
