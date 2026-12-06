@file:OptIn(ExperimentalFoundationApi::class)

package com.bytecalc.app.ui.screens

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.AngleMode
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*

/** label → text inserted in normal mode */
private val sciInsert = mapOf(
    "sin" to "sin(", "cos" to "cos(", "tan" to "tan(", "ln" to "ln(", "log" to "log(", "√" to "√", "x²" to "^2",
    "xʸ" to "^", "x!" to "!", "π" to "π", "e" to "e", "(" to "(", ")" to ")", "sin⁻¹" to "asin(", "cos⁻¹" to "acos(",
    "tan⁻¹" to "atan(", "sinh" to "sinh(", "cosh" to "cosh(", "tanh" to "tanh(", "∛" to "cbrt(", "10ˣ" to "10^",
    "eˣ" to "e^", "1/x" to "^(-1)", "|x|" to "abs(", "nCr" to "nCr(", "nPr" to "nPr(", "," to ",", "mod" to " mod ",
    "EXP" to "E", "Ans" to "Ans", "rand" to "rand()", "gcd" to "gcd(", "lcm" to "lcm("
)

/** label → (function/operator, arity) in RPN mode */
private val sciRpn = mapOf(
    "sin" to ("sin" to 1), "cos" to ("cos" to 1), "tan" to ("tan" to 1), "ln" to ("ln" to 1), "log" to ("log" to 1),
    "√" to ("sqrt" to 1), "x²" to ("sqr" to 1), "xʸ" to ("^" to 2), "x!" to ("!" to 1), "sin⁻¹" to ("asin" to 1),
    "cos⁻¹" to ("acos" to 1), "tan⁻¹" to ("atan" to 1), "sinh" to ("sinh" to 1), "cosh" to ("cosh" to 1),
    "tanh" to ("tanh" to 1), "∛" to ("cbrt" to 1), "10ˣ" to ("pow10" to 1), "eˣ" to ("exp" to 1), "1/x" to ("inv" to 1),
    "|x|" to ("abs" to 1), "nCr" to ("nCr" to 2), "nPr" to ("nPr" to 2), "mod" to ("mod" to 2), "gcd" to ("gcd" to 2), "lcm" to ("lcm" to 2)
)

@Composable
fun CalculatorScreen(onMenu: () -> Unit, onHistory: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val view = LocalView.current
    val clip = LocalClipboardManager.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var angle by remember { mutableStateOf(store.angle) }
    var fraction by remember { mutableStateOf(store.fractionMode) }
    var rpn by remember { mutableStateOf(store.rpnMode) }
    var sciOpen by remember { mutableStateOf(false) }
    var typeDialog by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val m = CalcModel

    // values sent from other screens (history, constants...)
    LaunchedEffect(Bus.insert) {
        Bus.insert?.let { if (rpn) it.toBigDecimalOrNull()?.let(m::rpnPush) else m.input(it); Bus.insert = null }
    }

    fun sciPress(label: String) {
        if (rpn) {
            when (label) {
                "π" -> m.rpnPush(Engine.eval("pi")); "e" -> m.rpnPush(Engine.eval("e"))
                "Ans" -> m.rpnPush(Engine.vars["ans"] ?: java.math.BigDecimal.ZERO)
                "rand" -> m.rpnPush(Engine.eval("rand()"))
                "EXP" -> m.rpnDigit("E")
                else -> sciRpn[label]?.let { (op, ar) ->
                    when (op) {
                        "sqr" -> { m.rpnPush(java.math.BigDecimal(2)); m.rpnApply("^", 2, ctx) }
                        "pow10" -> { m.rpnApply("pow10x", 1, ctx) }
                        "inv" -> { m.rpnApply("inv", 1, ctx) }
                        else -> m.rpnApply(op, ar, ctx)
                    }
                }
            }
        } else sciInsert[label]?.let(m::input)
    }

    fun pasteClipboard() {
        val t = clip.getText()?.text
        if (t.isNullOrBlank()) { Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show(); return }
        val clean = Engine.cleanPaste(t)
        if (rpn) {
            val v = clean.toBigDecimalOrNull()
            if (v == null) Toast.makeText(ctx, "RPN paste needs a single number", Toast.LENGTH_SHORT).show() else m.rpnPush(v)
        } else m.input(clean)
        view.tap(true)
    }
    val modeSwipe = LocalModeSwipe.current

    Column(Modifier.fillMaxSize().background(Black)) {
        // ---------------- top bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, "Modes", tint = Color.White) }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TopToggle(angle.name, true) {
                    angle = AngleMode.entries[(angle.ordinal + 1) % 3]; store.angle = angle
                }
                TopToggle("a b/c", fraction) { fraction = !fraction; store.fractionMode = fraction }
                TopToggle("RPN", rpn) { rpn = !rpn; store.rpnMode = rpn; m.error = null }
                TopText("↶", m.canUndo()) { m.undo() }
                TopText("↷", m.canRedo()) { m.redo() }
                TopText("📋", true) { pasteClipboard() }
                TopText("⌨", true) { typeDialog = true }
                TopText("🕘", true) { onHistory() }
            }
        }

        // ---------------- display
        Box(
            Modifier.fillMaxWidth().weight(if (landscape) 0.8f else 1f)
                .pointerInput(rpn) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (dx < -80f || dx > 80f) { view.tap(); if (rpn) m.rpnBack() else m.backspace() } }
                    ) { _, d -> dx += d }
                }
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 120f) onHistory() }) { _, d -> dy += d }
                }
                .pointerInput(Unit) { detectTapGestures(onLongPress = { pasteClipboard() }) }
                .padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            if (rpn) RpnDisplay() else NormalDisplay(fraction)
        }

        // ---------------- keypad
        if (landscape) {
            Row(Modifier.fillMaxWidth().weight(2f).padding(6.dp)) {
                SciGrid(store.sciKeys, columns = 6, modifier = Modifier.weight(1.3f).fillMaxHeight(), onKey = ::sciPress)
                MainPad(rpn, Modifier.weight(1f).fillMaxHeight(), onClearLong = { confirmClearHistory = true })
            }
        } else {
            Column(
                Modifier.fillMaxWidth().weight(if (sciOpen) 2.9f else 2.2f).padding(horizontal = 6.dp).padding(bottom = 6.dp)
                    .modeSwipe(modeSwipe)
                    .pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy < -100f) sciOpen = true else if (dy > 100f) sciOpen = false }) { _, d -> dy += d }
                    }
            ) {
                val keys = store.sciKeys
                if (sciOpen) {
                    SciGrid(keys, columns = 6, modifier = Modifier.fillMaxWidth().weight(1.25f), onKey = ::sciPress)
                } else {
                    SciGrid(keys.take(12), columns = 6, modifier = Modifier.fillMaxWidth().weight(0.6f), onKey = ::sciPress)
                }
                Box(
                    Modifier.fillMaxWidth().clickable { sciOpen = !sciOpen }.padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (sciOpen) "▾ fewer" else "▴ more functions · swipe ◂ ▸ to change mode", color = TextDim, fontSize = 12.sp) }
                MainPad(rpn, Modifier.fillMaxWidth().weight(2f), onClearLong = { confirmClearHistory = true })
            }
        }
    }

    if (typeDialog) TypeDialog(onDismiss = { typeDialog = false })
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear history?") },
            text = { Text("All unpinned history will be deleted. Pinned items are kept.") },
            confirmButton = { TextButton(onClick = { HistoryDb.get(ctx).clear(); confirmClearHistory = false; Toast.makeText(ctx, "History cleared", Toast.LENGTH_SHORT).show() }) { Text("Clear", color = Yellow) } },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TopToggle(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(50)).background(if (on) KeyOp else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp)
    ) { Text(text, color = if (on) Yellow else TextDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun TopText(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(50)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) { Text(text, color = if (enabled) Color.White else Line, fontSize = 17.sp) }
}

@Composable
private fun NormalDisplay(fraction: Boolean) {
    val m = CalcModel
    val preview = m.preview(fraction)
    Column(Modifier.fillMaxWidth().animateContentSize(), horizontalAlignment = Alignment.End) {
        val exprSize = when { m.expr.length > 40 -> 22.sp; m.expr.length > 22 -> 28.sp; m.result != null -> 26.sp; else -> 40.sp }
        Text(
            m.expr.ifEmpty { "0" }, color = if (m.result != null) TextDim else Color.White, fontSize = exprSize,
            textAlign = TextAlign.End, lineHeight = exprSize * 1.15f, maxLines = 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.verticalScroll(rememberScrollState())
        )
        Spacer(Modifier.height(6.dp))
        when {
            m.error != null -> Text(m.error!!, color = ErrorRed, fontSize = 22.sp)
            m.result != null -> {
                val r = m.result!!
                Text(
                    "= $r", color = Yellow, maxLines = 2, textAlign = TextAlign.End,
                    fontSize = if (r.length > 18) 30.sp else 46.sp, fontWeight = FontWeight.SemiBold
                )
                m.resultSub?.let { Text(it, color = TextDim, fontSize = 16.sp) }
            }
            preview != null -> Text(preview, color = TextDim, fontSize = 26.sp, maxLines = 1)
            else -> Text(" ", fontSize = 26.sp)
        }
    }
}

@Composable
private fun RpnDisplay() {
    val m = CalcModel
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        val shown = m.stack.takeLast(4)
        val labels = listOf("T", "Z", "Y", "X")
        (0 until 4).forEach { i ->
            val idx = i - (4 - shown.size)
            val v = if (idx >= 0) com.bytecalc.app.engine.Fmt.format(shown[idx]) else ""
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(labels[i], color = TextDim, fontSize = 14.sp, modifier = Modifier.width(24.dp))
                Text(v, color = if (i == 3 && m.entry.isEmpty()) Yellow else Color.White, fontSize = 24.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
        Text(if (m.entry.isEmpty()) " " else m.entry, color = Yellow, fontSize = 38.sp, maxLines = 1)
        m.error?.let { Text(it, color = ErrorRed, fontSize = 16.sp) }
    }
}

@Composable
private fun SciGrid(keys: List<String>, columns: Int, modifier: Modifier, onKey: (String) -> Unit) {
    val rows = keys.chunked(columns)
    Column(modifier.verticalScroll(rememberScrollState())) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(46.dp)) {
                row.forEach { k ->
                    CalcKey(k, Modifier.weight(1f).fillMaxHeight(), bg = Color(0xFF111112), fg = Color.White, fontSize = 16.sp) { onKey(k) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MainPad(rpn: Boolean, modifier: Modifier, onClearLong: () -> Unit) {
    val ctx = LocalContext.current
    val m = CalcModel
    val rows: List<List<String>> = if (rpn) listOf(
        listOf("C", "SWAP", "DROP", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"), listOf("0", ".", "⌫", "ENTER")
    ) else listOf(
        listOf("C", "( )", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"), listOf("0", ".", "⌫", "=")
    )
    Column(modifier) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                row.forEach { k ->
                    val isEq = k == "=" || k == "ENTER"
                    val isOp = k in listOf("÷", "×", "−", "+")
                    val isFn = k in listOf("C", "( )", "%", "SWAP", "DROP", "⌫")
                    CalcKey(
                        k, Modifier.weight(1f).fillMaxHeight(),
                        bg = when { isEq -> Yellow; isOp -> KeyOp; else -> KeyGrey },
                        fg = when { isEq -> Black; isOp || isFn -> Yellow; else -> Color.White },
                        fontSize = if (k.length > 3) 16.sp else 26.sp,
                        onLongClick = when (k) {
                            "C" -> onClearLong
                            "⌫" -> { { if (rpn) m.rpnClear() else m.clear() } }
                            else -> null
                        }
                    ) {
                        if (rpn) when (k) {
                            "C" -> m.rpnClear(); "SWAP" -> m.rpnSwap(); "DROP" -> m.rpnDrop(); "⌫" -> m.rpnBack()
                            "ENTER" -> m.rpnEnter()
                            "÷" -> m.rpnApply("/", 2, ctx); "×" -> m.rpnApply("*", 2, ctx)
                            "−" -> m.rpnApply("-", 2, ctx); "+" -> m.rpnApply("+", 2, ctx)
                            else -> m.rpnDigit(k)
                        } else when (k) {
                            "C" -> m.clear(); "( )" -> m.paren(); "⌫" -> m.backspace(); "=" -> m.evaluate(ctx)
                            else -> m.input(k)
                        }
                    }
                }
            }
        }
    }
}

/** Free typing with the system keyboard: variables (x = 5), functions (f(x) = x^2), calculus, anything. */
@Composable
private fun TypeDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(CalcModel.expr) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type expression") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(text, { text = it }, "Expression", numeric = false, smartPaste = true)
                Text(
                    "Examples:\n x = 5   ·   f(x) = x^2 + 3x   ·   f(4)\n deriv(x^3, x, 2)   ·   integ(sin(x), x, 0, pi)\n sum(k^2, k, 1, 10)   ·   log(8, 2)   ·   17 mod 5",
                    color = TextDim, fontSize = 13.sp
                )
            }
        },
        confirmButton = { TextButton(onClick = { CalcModel.setExpression(text); CalcModel.evaluate(ctx); onDismiss() }) { Text("=", color = Yellow, fontSize = 20.sp) } },
        dismissButton = { TextButton(onClick = { CalcModel.setExpression(text); onDismiss() }) { Text("Insert") } }
    )
}
