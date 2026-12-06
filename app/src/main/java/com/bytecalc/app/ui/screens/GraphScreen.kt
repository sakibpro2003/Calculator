package com.bytecalc.app.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.engine.AngleMode
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.engine.Node
import com.bytecalc.app.engine.parseExpression
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*
import kotlin.math.*

private val curveColors = listOf(Yellow, Color(0xFF4FC3F7), Color(0xFFFF8A80))

@Composable
fun GraphScreen(onMenu: () -> Unit) {
    val fns = remember { mutableStateListOf("sin(x)", "x^2/4", "") }
    var cx by remember { mutableFloatStateOf(0f) }      // world x at screen centre
    var cy by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(60f) }  // pixels per unit
    var trace by remember { mutableStateOf<Offset?>(null) }

    // graphs always use radians, regardless of the calculator's angle setting
    val parsed: List<Node?> = fns.map { s -> if (s.isBlank()) null else runCatching { parseExpression(s) }.getOrNull() }

    fun f(n: Node, x: Double): Double {
        val saved = Engine.angle
        Engine.angle = AngleMode.RAD
        return try { Engine.evalD(n, mapOf("x" to x)) } catch (_: Exception) { Double.NaN } finally { Engine.angle = saved }
    }

    ScreenScaffold("Graphing", onMenu = onMenu, actions = {
        TextButton(onClick = { cx = 0f; cy = 0f; scale = 60f; trace = null }) { Text("Reset", color = Yellow) }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp)) {
            fns.forEachIndexed { i, s ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(curveColors[i]))
                    Spacer(Modifier.width(8.dp))
                    Field(s, { fns[i] = it }, "y${i + 1} = f(x)", Modifier.weight(1f), numeric = false)
                }
                if (s.isNotBlank() && parsed[i] == null) ErrorText("Can't read y${i + 1}")
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF060606))) {
                Canvas(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                val w = size.width / 2f; val h = size.height / 2f
                                // keep the point under the fingers fixed while zooming
                                val wx = cx + (centroid.x - w) / scale
                                val wy = cy - (centroid.y - h) / scale
                                scale = (scale * zoom).coerceIn(0.5f, 50000f)
                                cx = wx - (centroid.x - w) / scale - pan.x / scale
                                cy = wy + (centroid.y - h) / scale + pan.y / scale
                            }
                        }
                        .pointerInput(Unit) { detectTapGestures { trace = it } }
                ) {
                    val w = size.width; val h = size.height
                    fun sx(x: Double) = (w / 2 + (x - cx) * scale).toFloat()
                    fun sy(y: Double) = (h / 2 - (y - cy) * scale).toFloat()
                    fun wx(px: Float) = cx + (px - w / 2) / scale.toDouble()

                    // grid step: 1, 2 or 5 × 10^k, about 80 px apart
                    val raw = 80 / scale.toDouble()
                    val mag = 10.0.pow(floor(log10(raw)))
                    val step = listOf(1.0, 2.0, 5.0, 10.0).map { it * mag }.first { it >= raw }
                    val paint = Paint().apply { color = TextDim.toArgb(); textSize = 26f; isAntiAlias = true }
                    var gx = floor(wx(0f) / step) * step
                    while (sx(gx) < w) {
                        drawLine(Line.copy(alpha = 0.45f), Offset(sx(gx), 0f), Offset(sx(gx), h), 1f)
                        if (abs(gx) > step / 2) drawContext.canvas.nativeCanvas.drawText(Fmt.d(gx, 6), sx(gx) + 4, (sy(0.0) + 28).coerceIn(28f, h - 6), paint)
                        gx += step
                    }
                    val yTop = cy + h / 2 / scale.toDouble()
                    var gy = floor((cy - h / 2 / scale.toDouble()) / step) * step
                    while (gy <= yTop) {
                        drawLine(Line.copy(alpha = 0.45f), Offset(0f, sy(gy)), Offset(w, sy(gy)), 1f)
                        if (abs(gy) > step / 2) drawContext.canvas.nativeCanvas.drawText(Fmt.d(gy, 6), (sx(0.0) + 6).coerceIn(4f, w - 80), sy(gy) - 6, paint)
                        gy += step
                    }
                    drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, sy(0.0)), Offset(w, sy(0.0)), 2f)
                    drawLine(Color.White.copy(alpha = 0.8f), Offset(sx(0.0), 0f), Offset(sx(0.0), h), 2f)

                    parsed.forEachIndexed { i, n ->
                        if (n == null) return@forEachIndexed
                        val path = Path()
                        var pen = false
                        var lastY = 0f
                        var px = 0f
                        while (px <= w) {
                            val y = f(n, wx(px))
                            if (y.isNaN() || y.isInfinite()) { pen = false } else {
                                val py = sy(y).coerceIn(-h * 4, h * 5)
                                if (pen && abs(py - lastY) > h * 1.5f) pen = false // asymptote: don't join
                                if (pen) path.lineTo(px, py) else path.moveTo(px, py)
                                pen = true; lastY = py
                            }
                            px += 2f
                        }
                        drawPath(path, curveColors[i], style = Stroke(width = 4f))
                    }

                    trace?.let { t ->
                        val x = wx(t.x)
                        drawLine(Yellow.copy(alpha = 0.5f), Offset(t.x, 0f), Offset(t.x, h), 2f)
                        val tp = Paint().apply { textSize = 32f; isAntiAlias = true }
                        var row = 0
                        tp.color = Color.White.toArgb()
                        drawContext.canvas.nativeCanvas.drawText("x = ${Fmt.d(x, 6)}", 16f, 40f, tp)
                        parsed.forEachIndexed { i, n ->
                            if (n == null) return@forEachIndexed
                            val y = f(n, x)
                            row++
                            tp.color = curveColors[i].toArgb()
                            drawContext.canvas.nativeCanvas.drawText("y${i + 1} = ${Fmt.d(y, 6)}", 16f, 40f + row * 38f, tp)
                            if (!y.isNaN()) drawCircle(curveColors[i], 8f, Offset(t.x, sy(y)))
                        }
                    }
                }
            }
            Text("Pinch to zoom · drag to move · tap to trace. Angles in radians.", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}
