package com.bytecalc.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.NoteSheet
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*
import kotlinx.coroutines.delay
import java.math.BigDecimal

/** Evaluates each line of a notepad sheet. Words that aren't math are treated as labels. */
object NoteEval {
    data class Line(val value: BigDecimal?, val isTotal: Boolean = false)

    private val known: Set<String> get() = Engine.builtinFunctions.toSet() + Engine.constants.keys + Engine.vars.keys + Engine.userFuncs.keys

    fun evaluate(text: String): Pair<List<Line>, BigDecimal> {
        val env = HashMap<String, BigDecimal>()
        var running = BigDecimal.ZERO   // since the last "total" line
        var grand = BigDecimal.ZERO
        val out = text.lines().map { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() || line.startsWith("#") || line.startsWith("//") -> Line(null)
                line.lowercase().let { it == "total" || it == "sum" || it == "=" || it.startsWith("total:") } -> {
                    val t = running; running = BigDecimal.ZERO; env["total"] = t; Line(t, true)
                }
                else -> {
                    val v = one(line, env)
                    if (v != null) { running = running.add(v); grand = grand.add(v); env["prev"] = v }
                    Line(v)
                }
            }
        }
        return out to grand
    }

    private fun one(line: String, env: HashMap<String, BigDecimal>): BigDecimal? {
        val asg = Regex("^([a-zA-Z_]\\w*)\\s*=(.+)$").find(line)
        if (asg != null) {
            val v = tryExpr(asg.groupValues[2], env) ?: return null
            env[asg.groupValues[1].lowercase()] = v
            return v
        }
        return tryExpr(line, env)
    }

    private fun tryExpr(s: String, env: Map<String, BigDecimal>): BigDecimal? {
        val clean = Engine.cleanPaste(s).replace(":", " ")
        runCatching { return Engine.eval(clean, env) }
        // drop label words: "rent 12000" → "12000", "food 3500 + snacks 400" → "3500 + 400"
        val stripped = Regex("[A-Za-z_][A-Za-z_0-9]*").replace(clean) { m ->
            if (m.value.lowercase() in known || m.value.lowercase() in env.keys) m.value else ""
        }.replace(Regex("^[^0-9(.\\-√a-zA-Z]+"), "").trim()
        if (stripped.isEmpty() || !stripped.any { it.isDigit() }) return null
        return runCatching { Engine.eval(stripped, env) }.getOrNull()
    }
}

@Composable
fun NotepadScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { HistoryDb.get(ctx) }
    var sheets by remember { mutableStateOf(db.notes()) }
    var current by remember { mutableStateOf<NoteSheet?>(null) }

    val open = current
    if (open == null) {
        ScreenScaffold("Notepad", onMenu = onMenu, actions = {
            IconButton(onClick = {
                val id = db.saveNote(null, "Sheet ${sheets.size + 1}", "# Monthly budget\nrent 12000\nfood 6500\ninternet 1000\ntransport 2500\ntotal")
                sheets = db.notes(); current = sheets.firstOrNull { it.id == id }
            }) { Icon(Icons.Default.Add, "New sheet", tint = Yellow) }
        }) { pad ->
            Page(pad) {
                Text("Write lines like “rent 12000”. Each line is calculated, words are treated as labels. Write “total” to add up the lines above; use name = value to reuse numbers.", color = TextDim, fontSize = 13.sp)
                if (sheets.isEmpty()) Text("No sheets yet. Tap + to start one.", color = TextDim)
                sheets.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KeyGrey).clickable { current = s }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.title, fontWeight = FontWeight.SemiBold)
                            Text(s.body.lines().firstOrNull { it.isNotBlank() } ?: "", color = TextDim, fontSize = 13.sp, maxLines = 1)
                        }
                        Text(Fmt.format(NoteEval.evaluate(s.body).second), color = Yellow)
                    }
                }
            }
        }
        return
    }

    var title by remember(open.id) { mutableStateOf(open.title) }
    var body by remember(open.id) { mutableStateOf(open.body) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(title, body) { delay(400); db.saveNote(open.id, title.ifBlank { "Untitled" }, body) }
    val (lines, grand) = remember(body) { NoteEval.evaluate(body) }

    ScreenScaffold("Notepad", onBack = { db.saveNote(open.id, title.ifBlank { "Untitled" }, body); sheets = db.notes(); current = null }, actions = {
        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete sheet") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            Field(title, { title = it }, "Title", numeric = false)
            Spacer(Modifier.height(8.dp))
            val style = TextStyle(color = Color.White, fontSize = 17.sp, lineHeight = 26.sp, fontFamily = FontFamily.Monospace)
            Row(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                BasicTextField(
                    value = body, onValueChange = { body = it }, textStyle = style, cursorBrush = SolidColor(Yellow),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                )
                Column(Modifier.widthIn(min = 90.dp).padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                    lines.forEach { l ->
                        Text(
                            l.value?.let { Fmt.format(it) } ?: "", maxLines = 1,
                            style = style.copy(color = if (l.isTotal) Yellow else TextDim, fontWeight = if (l.isTotal) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.End)
                        )
                    }
                }
            }
            HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text("Sum of all lines", color = TextDim, modifier = Modifier.weight(1f))
                Text(Fmt.format(grand), color = Yellow, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “$title”?") },
        confirmButton = { TextButton(onClick = { db.deleteNote(open.id); sheets = db.notes(); current = null; confirmDelete = false }) { Text("Delete", color = Yellow) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}
