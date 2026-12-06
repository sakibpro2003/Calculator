package com.bytecalc.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.BuildConfig
import com.bytecalc.app.MainActivity
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.*
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*

// ============================================================ Variables & functions

@Composable
fun FunctionsScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    var input by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }

    ScreenScaffold("Variables & functions", onMenu = onMenu) { pad ->
        Page(pad) {
            Text("Define once, use anywhere in the calculator, notepad and graphs.", color = TextDim, fontSize = 13.sp)
            Field(input, { input = it }, "e.g. rate = 9.5   or   f(x) = x^2 + 3x", numeric = false)
            PrimaryButton("Save", Modifier.fillMaxWidth()) {
                msg = try {
                    val r = Engine.execute(input, setAns = false)
                    store.saveVariables(); version++; input = ""
                    r.info?.let { info -> info + (r.value?.let { Fmt.format(it) } ?: "") } ?: "Saved"
                } catch (e: CalcException) { "⚠ " + e.message } catch (e: Exception) { "⚠ Invalid" }
            }
            msg?.let { Text(it, color = if (it.startsWith("⚠")) ErrorRed else Yellow) }

            key(version) {
                SectionTitle("Functions")
                if (Engine.userFuncs.isEmpty()) Text("None yet", color = TextDim)
                Engine.userFuncs.values.toList().forEach { f ->
                    ItemRow(f.source) { store.deleteFunction(f.name); version++ }
                }
                SectionTitle("Variables")
                Engine.vars.entries.sortedBy { it.key }.forEach { (k, v) ->
                    ItemRow("$k = ${Fmt.format(v)}", deletable = k != "ans") { store.deleteVariable(k); version++ }
                }
            }
            SectionTitle("Built-in functions")
            Text(Engine.builtinFunctions.filter { it != "mod" }.joinToString("  "), color = TextDim, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            Text(
                "Calculus: deriv(f, x, at) · integ(f, x, a, b) · sum(f, k, a, b) · prod(f, k, a, b)\n" +
                    "Other: log(x, base) · root(x, n) · round(x, digits) · x mod y · n! · 15% · 200 + 10%",
                color = TextDim, fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun ItemRow(text: String, deletable: Boolean = true, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KeyGrey).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        if (deletable) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete", tint = TextDim) }
    }
}

// ============================================================ Settings

@Composable
fun SettingsScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    var decimals by remember { mutableIntStateOf(store.decimals) }
    var grouping by remember { mutableStateOf(store.grouping) }
    var eng by remember { mutableStateOf(store.engineering) }
    var angle by remember { mutableStateOf(store.angle) }
    var haptics by remember { mutableStateOf(store.haptics) }
    var hz by remember { mutableStateOf(store.highRefresh) }
    var autoClear by remember { mutableIntStateOf(store.autoClearDays) }
    val keys = remember { mutableStateListOf(*store.sciKeys.toTypedArray()) }
    var confirmClear by remember { mutableStateOf(false) }

    ScreenScaffold("Settings", onMenu = onMenu) { pad ->
        Page(pad) {
            SectionTitle("Numbers")
            Text("Decimal places", color = TextDim, fontSize = 13.sp)
            Chips(listOf("Auto", "0", "2", "4", "6", "8", "10"), if (decimals < 0) "Auto" else decimals.toString(), {
                decimals = if (it == "Auto") -1 else it.toInt(); store.decimals = decimals
            })
            Text("Thousands separator", color = TextDim, fontSize = 13.sp)
            Chips(listOf("1,000,000", "10,00,000", "1000000"), when (grouping) { Grouping.INTERNATIONAL -> "1,000,000"; Grouping.LAKH -> "10,00,000"; Grouping.NONE -> "1000000" }, {
                grouping = when (it) { "1,000,000" -> Grouping.INTERNATIONAL; "10,00,000" -> Grouping.LAKH; else -> Grouping.NONE }
                store.grouping = grouping
            })
            Toggle("Engineering notation (k, M, m, µ …)", eng) { eng = it; store.engineering = it }
            Text("Angle unit", color = TextDim, fontSize = 13.sp)
            Chips(AngleMode.entries.map { it.name }, angle.name, { angle = AngleMode.valueOf(it); store.angle = angle })

            SectionTitle("Feel")
            Toggle("Haptic feedback", haptics) { haptics = it; store.haptics = it }
            Toggle("High refresh rate (up to 120 Hz)", hz) { hz = it; store.highRefresh = it; (ctx as? MainActivity)?.applyRefreshRate() }

            SectionTitle("History")
            Text("Auto-delete unpinned history", color = TextDim, fontSize = 13.sp)
            Chips(listOf("Never", "30 days", "90 days"), when (autoClear) { 30 -> "30 days"; 90 -> "90 days"; else -> "Never" }, {
                autoClear = when (it) { "30 days" -> 30; "90 days" -> 90; else -> 0 }
                store.autoClearDays = autoClear
                HistoryDb.get(ctx).clearOlderThan(autoClear)
            })
            OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) { Text("Clear history", color = ErrorRed) }

            SectionTitle("Scientific keys order")
            Text("Hold the ≡ handle and drag a key to move it. The first 12 show without expanding.", color = TextDim, fontSize = 13.sp)
            KeyOrderList(keys) { store.sciKeys = keys.toList() }
            TextButton(onClick = { keys.clear(); keys.addAll(Store.DEFAULT_SCI_KEYS); store.sciKeys = Store.DEFAULT_SCI_KEYS }) { Text("Reset key order", color = Yellow) }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear history?") },
        text = { Text("All unpinned history will be deleted. Pinned items are kept.") },
        confirmButton = { TextButton(onClick = { HistoryDb.get(ctx).clear(); confirmClear = false; Toast.makeText(ctx, "History cleared", Toast.LENGTH_SHORT).show() }) { Text("Clear", color = Yellow) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
    )
}

/** Drag-and-drop list. Hold the ≡ handle and move up/down; rows swap as you cross their middle. */
@Composable
private fun KeyOrderList(keys: androidx.compose.runtime.snapshots.SnapshotStateList<String>, onDone: () -> Unit) {
    val rowHeight = 48.dp
    val rowPx = with(LocalDensity.current) { (rowHeight + 8.dp).toPx() } // row height + the 8dp gap Panel puts between rows
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Panel {
        keys.toList().forEachIndexed { _, k ->
            key(k) {
                val index = keys.indexOf(k)
                val active = dragging == k
                Row(
                    Modifier.fillMaxWidth().height(rowHeight)
                        .zIndex(if (active) 1f else 0f)
                        .offset { IntOffset(0, if (active) dragY.roundToInt() else 0) }
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) KeyOp else Color.Transparent),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}", color = if (index < 12) Yellow else TextDim, modifier = Modifier.width(32.dp).padding(start = 8.dp), fontSize = 13.sp)
                    Text(k, modifier = Modifier.weight(1f), fontSize = 17.sp)
                    Box(
                        Modifier.width(56.dp).fillMaxHeight().pointerInput(k) {
                            detectDragGestures(
                                onDragStart = { dragging = k; dragY = 0f },
                                onDragEnd = { dragging = null; dragY = 0f; onDone() },
                                onDragCancel = { dragging = null; dragY = 0f; onDone() }
                            ) { change, amount ->
                                change.consume()
                                dragY += amount.y
                                val i = keys.indexOf(k)
                                if (dragY > rowPx / 2 && i < keys.lastIndex) { keys.add(i + 1, keys.removeAt(i)); dragY -= rowPx }
                                else if (dragY < -rowPx / 2 && i > 0) { keys.add(i - 1, keys.removeAt(i)); dragY += rowPx }
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("≡", color = if (active) Yellow else TextDim, fontSize = 24.sp) }
                }
            }
        }
    }
}

@Composable
private fun Toggle(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedThumbColor = Black, checkedTrackColor = Yellow))
    }
}

// ============================================================ About

@Composable
fun AboutScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0" }
    ScreenScaffold("About", onMenu = onMenu) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Yellow), contentAlignment = Alignment.Center) {
                Text("01", color = Black, fontSize = 40.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(20.dp))
            Text("ByteCalc", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Version $version" + if (BuildConfig.ONLINE) "" else " · Lite (no permissions)", color = TextDim)
            Spacer(Modifier.height(28.dp))
            Text("Engineered by", color = TextDim, fontSize = 14.sp)
            Text("Sakib Prodhan", color = Yellow, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "sakibprodhan2003@gmail.com", color = Color.White, fontSize = 16.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:sakibprodhan2003@gmail.com"))
                            .putExtra(Intent.EXTRA_SUBJECT, "ByteCalc feedback"))
                    }
                }.padding(8.dp)
            )
            Spacer(Modifier.height(28.dp))
            Text(
                "A fast, lightweight calculator suite for engineers.\nNo ads. No tracking. Works offline.",
                color = TextDim, textAlign = TextAlign.Center, fontSize = 14.sp
            )
        }
    }
}
