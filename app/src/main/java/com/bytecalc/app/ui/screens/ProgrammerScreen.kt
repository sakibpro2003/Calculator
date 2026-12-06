package com.bytecalc.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.engine.CalcException
import com.bytecalc.app.engine.Programmer
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*

@Composable
fun ProgrammerScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    var base by remember { mutableIntStateOf(10) }
    var bits by remember { mutableIntStateOf(Programmer.bits) }
    var signed by remember { mutableStateOf(Programmer.signed) }
    var expr by remember { mutableStateOf("") }
    var value by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }

    fun recompute(save: Boolean = false) {
        Programmer.bits = bits; Programmer.signed = signed
        if (expr.isBlank()) { value = 0; error = null; return }
        try {
            value = Programmer.eval(expr, base); error = null
            if (save) {
                HistoryDb.get(ctx).add("$expr (base $base)", Programmer.toBase(value, 10) + " = 0x" + Programmer.toBase(value, 16), "Programmer")
                done = true
            }
        } catch (e: CalcException) { if (save) error = e.message } catch (e: Exception) { if (save) error = "Invalid" }
    }

    fun press(k: String) {
        when (k) {
            "AC" -> { expr = ""; value = 0; error = null }
            "⌫" -> expr = expr.trimEnd().let { s ->
                val w = Regex("(AND|NAND|NOR|XOR|OR|NOT|MOD|<<|>>>|>>)\\s*$").find(s)
                if (w != null) s.substring(0, w.range.first).trimEnd() + (if (w.range.first > 0) " " else "") else s.dropLast(1)
            }.let { if (it.isBlank()) "" else it }
            "=" -> { recompute(true); if (error == null) expr = Programmer.toBase(value, base) }
            else -> {
                val word = k in listOf("AND", "OR", "XOR", "NOT", "NAND", "NOR", "MOD", "<<", ">>", ">>>", "+", "−", "×", "÷")
                if (done && !word) expr = ""
                done = false
                expr += if (word) " $k " else k
            }
        }
        if (k != "=") recompute()
    }

    ScreenScaffold("Programmer", onMenu = onMenu) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 10.dp)) {
            // base readouts — tap one to switch input base
            Panel {
                listOf(16 to "HEX", 10 to "DEC", 8 to "OCT", 2 to "BIN").forEach { (b, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (b == base) KeyOp else Color.Transparent)
                            .clickable {
                                if (b != base) {
                                    expr = if (expr.isBlank()) "" else Programmer.toBase(value, b)
                                    base = b; recompute()
                                }
                            }.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(name, color = if (b == base) Yellow else TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                        Text(
                            if (b == 2) Programmer.binaryGrouped(value, bits) else Programmer.toBase(value, b, bits),
                            color = Color.White, fontFamily = FontFamily.Monospace, fontSize = if (b == 2) 12.sp else 16.sp,
                            textAlign = TextAlign.End, modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Chips(listOf("8", "16", "32", "64"), bits.toString(), { bits = it.toInt(); recompute() }, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Chips(listOf("Signed", "Unsigned"), if (signed) "Signed" else "Unsigned", { signed = it == "Signed"; recompute() })
            }
            Text(
                expr.ifEmpty { "0" }, color = Color.White, fontSize = 26.sp, textAlign = TextAlign.End, maxLines = 2,
                fontFamily = FontFamily.Monospace, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            ErrorText(error)

            val keys = listOf(
                listOf("AND", "OR", "XOR", "NOT", "AC"),
                listOf("NAND", "NOR", "<<", ">>", "⌫"),
                listOf("A", "B", "C", "(", ")"),
                listOf("D", "E", "F", ">>>", "÷"),
                listOf("7", "8", "9", "MOD", "×"),
                listOf("4", "5", "6", "−", "+"),
                listOf("1", "2", "3", "0", "=")
            )
            Column(Modifier.fillMaxWidth().weight(1f)) {
                keys.forEach { row ->
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        row.forEach { label ->
                            val digitVal = if (label.length == 1) Character.digit(label[0], 16) else -1
                            val isDigit = digitVal >= 0
                            val enabled = !isDigit || digitVal < base
                            val isEq = label == "="
                            CalcKey(
                                label, Modifier.weight(1f).fillMaxHeight(),
                                bg = when { isEq -> Yellow; isDigit -> KeyGrey; else -> KeyOp },
                                fg = when { isEq -> Black; !enabled -> Line; isDigit -> Color.White; else -> Yellow },
                                fontSize = if (label.length > 2) 15.sp else 22.sp
                            ) {
                                if (enabled) press(label)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
