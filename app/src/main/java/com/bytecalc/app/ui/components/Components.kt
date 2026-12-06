@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.bytecalc.app.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.bytecalc.app.data.Store
import com.bytecalc.app.ui.theme.*

/** Shared cross-screen state: lets other modes send a value into the main calculator. */
object Bus {
    var insert by mutableStateOf<String?>(null)
}

/** Called with +1 (next mode) or -1 (previous mode). Provided by the app root. */
val LocalModeSwipe = compositionLocalOf<(Int) -> Unit> { {} }

/** Swipe left = next mode, swipe right = previous mode. */
fun Modifier.modeSwipe(onSwipe: (Int) -> Unit): Modifier = pointerInput(Unit) {
    var dx = 0f
    detectHorizontalDragGestures(
        onDragStart = { dx = 0f },
        onDragEnd = { if (dx < -110f) onSwipe(1) else if (dx > 110f) onSwipe(-1) }
    ) { _, d -> dx += d }
}

fun View.tap(strong: Boolean = false) {
    if (!Store.get(context).haptics) return
    performHapticFeedback(if (strong) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
}

@Composable
fun CalcKey(
    label: String,
    modifier: Modifier = Modifier,
    bg: Color = KeyGrey,
    fg: Color = Color.White,
    fontSize: TextUnit = 24.sp,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Box(
        modifier
            .padding(3.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .combinedClickable(
                onClick = { view.tap(); onClick() },
                onLongClick = onLongClick?.let { lc -> { view.tap(true); lc() } }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = fontSize, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun ScreenScaffold(
    title: String,
    onMenu: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val swipe = LocalModeSwipe.current
    Scaffold(
        containerColor = Black,
        topBar = {
            TopAppBar(
                modifier = Modifier.modeSwipe(swipe),
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    when {
                        onBack != null -> IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        onMenu != null -> IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, "Menu") }
                        else -> {}
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Black, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White)
            )
        },
        content = content
    )
}

/** Standard scrolling page body for tool screens. */
@Composable
fun Page(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    numeric: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    smartPaste: Boolean = numeric
) {
    OutlinedTextField(
        // a jump of more than one character means text was pasted: clean "৳1,25,000", "1.5k", "$ 2,000.50" etc.
        value = value,
        onValueChange = { new -> onChange(if (smartPaste && new.length - value.length > 1) com.bytecalc.app.engine.Engine.cleanPaste(new) else new) },
        label = { Text(label) }, modifier = modifier,
        singleLine = singleLine, minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Yellow, unfocusedBorderColor = Line, focusedLabelColor = Yellow, cursorColor = Yellow
        )
    )
}

@Composable
fun Chips(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Yellow else KeyGrey)
                    .clickable { onSelect(o) }.padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text(o, color = if (on) Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
fun <T> Picker(label: String, items: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))
                .clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(label, color = TextDim, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text(selected), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Icon(Icons.Default.ArrowDropDown, null, tint = Yellow)
            }
        }
        DropdownMenu(open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 400.dp)) {
            items.forEach { it ->
                DropdownMenuItem(text = { Text(text(it)) }, onClick = { onSelect(it); open = false })
            }
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KeyGrey).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
}

/** Label/value rows. Long-press a row to copy its value. */
@Composable
fun ResultRows(rows: List<Pair<String, String>>, mono: Boolean = false) {
    if (rows.isEmpty()) return
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    Panel {
        rows.forEach { (k, v) ->
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = {
                    clip.setText(AnnotatedString(v)); Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }).padding(vertical = 3.dp)
            ) {
                Text(k, color = TextDim, fontSize = 14.sp, modifier = Modifier.weight(0.42f))
                Text(v, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.58f),
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
            }
        }
    }
}

@Composable
fun ErrorText(msg: String?) {
    if (msg != null) Text(msg, color = ErrorRed, fontSize = 14.sp)
}

@Composable
fun BigResult(text: String, sub: String? = null) {
    Panel {
        Text(text, color = Yellow, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        if (sub != null) Text(sub, color = TextDim, fontSize = 14.sp)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/** Parses a field that may contain an expression ("12*3", "1.5k"). Returns null if empty/invalid. */
fun num(s: String): Double? {
    if (s.isBlank()) return null
    s.trim().toDoubleOrNull()?.let { return it }
    return com.bytecalc.app.engine.Engine.tryEval(com.bytecalc.app.engine.Engine.cleanPaste(s))?.toDouble()
}
