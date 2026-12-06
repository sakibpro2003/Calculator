@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.bytecalc.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.HistoryItem
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun dayLabel(t: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val today = Calendar.getInstance()
    fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (same(c, today)) return "Today"
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (same(c, today)) return "Yesterday"
    return SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(t))
}

@Composable
fun HistoryScreen(onMenu: () -> Unit, toCalc: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { HistoryDb.get(ctx) }
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("All") }
    var version by remember { mutableIntStateOf(0) }
    val list = remember(query, mode, version) { db.list(query, if (mode == "All") null else mode) }
    val modes = remember(version) { listOf("All") + db.modes() }
    var noteFor by remember { mutableStateOf<HistoryItem?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun use(text: String) {
        if (text.toBigDecimalOrNull() == null) {
            android.widget.Toast.makeText(ctx, "This result isn't a single number", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        Bus.insert = text; toCalc()
    }

    ScreenScaffold("History", onMenu = onMenu, actions = {
        IconButton(onClick = { confirmClear = true }) { Icon(Icons.Default.Delete, "Clear history") }
    }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                Field(query, { query = it }, "Search numbers, expressions, notes", numeric = false)
                Spacer(Modifier.height(8.dp))
                Chips(modes, mode, { mode = it })
                Spacer(Modifier.height(4.dp))
                Text("Tap: use result · Long-press: edit expression · Swipe: delete", color = TextDim, fontSize = 12.sp)
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No history yet", color = TextDim) }
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    var lastHeader: String? = null
                    val pinned = list.filter { it.pinned }
                    if (pinned.isNotEmpty()) {
                        item(key = "h_pinned") { DayHeader("★ Pinned") }
                        items(pinned, key = { "p${it.id}" }) { h ->
                            HistoryRow(h, time, onUse = { use(h.result) }, onEdit = { CalcModel.setExpression(h.expr); toCalc() },
                                onPin = { db.setPinned(h.id, false); version++ }, onNote = { noteFor = h }, onDelete = {})
                        }
                    }
                    list.filter { !it.pinned }.forEach { h ->
                        val label = dayLabel(h.time)
                        if (label != lastHeader) {
                            lastHeader = label
                            item(key = "h_$label") { DayHeader(label) }
                        }
                        item(key = h.id) {
                            HistoryRow(h, time, onUse = { use(h.result) }, onEdit = { CalcModel.setExpression(h.expr); toCalc() },
                                onPin = { db.setPinned(h.id, true); version++ }, onNote = { noteFor = h },
                                onDelete = {
                                    db.delete(h.id); version++
                                    scope.launch {
                                        val r = snack.showSnackbar("Deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                                        if (r == SnackbarResult.ActionPerformed) { db.restore(h); version++ }
                                    }
                                })
                        }
                    }
                }
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }

    noteFor?.let { h ->
        var text by remember(h.id) { mutableStateOf(h.note) }
        AlertDialog(
            onDismissRequest = { noteFor = null },
            title = { Text("Note") },
            text = { Field(text, { text = it }, "e.g. EMI for bike loan", numeric = false) },
            confirmButton = { TextButton(onClick = { db.setNote(h.id, text.trim()); noteFor = null; version++ }) { Text("Save", color = Yellow) } },
            dismissButton = { TextButton(onClick = { noteFor = null }) { Text("Cancel") } }
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear history?") },
        text = { Text("All unpinned history will be deleted. Pinned items are kept.") },
        confirmButton = { TextButton(onClick = { db.clear(); confirmClear = false; version++ }) { Text("Clear", color = Yellow) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
    )
}

@Composable
private fun DayHeader(text: String) {
    Text(text, color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp))
}

@Composable
private fun HistoryRow(
    h: HistoryItem, time: SimpleDateFormat,
    onUse: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onNote: () -> Unit, onDelete: () -> Unit
) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v != SwipeToDismissBoxValue.Settled && !h.pinned) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !h.pinned,
        enableDismissFromEndToStart = !h.pinned,
        backgroundContent = {
            Box(Modifier.fillMaxSize().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(ErrorRed.copy(alpha = 0.25f)).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd) { Icon(Icons.Default.Delete, null, tint = ErrorRed) }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(KeyGrey)
                .combinedClickable(onClick = onUse, onLongClick = onEdit).padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(h.expr, color = TextDim, fontSize = 14.sp, maxLines = 2)
                val r = h.result.toBigDecimalOrNull()?.let { Fmt.format(it) } ?: h.result
                Text("= $r", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                Row {
                    Text("${h.mode} · ${time.format(Date(h.time))}", color = Line, fontSize = 11.sp)
                    if (h.note.isNotEmpty()) Text("  ·  ${h.note}", color = Yellow, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Start)
                }
            }
            IconButton(onClick = onNote) { Icon(Icons.Default.Edit, "Note", tint = if (h.note.isNotEmpty()) Yellow else TextDim, modifier = Modifier.size(18.dp)) }
            IconButton(onClick = onPin) { Icon(Icons.Default.Star, "Pin", tint = if (h.pinned) Yellow else TextDim) }
        }
    }
}
