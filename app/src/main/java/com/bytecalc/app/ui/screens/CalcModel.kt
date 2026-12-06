package com.bytecalc.app.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.CalcException
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt
import java.math.BigDecimal

/** Calculator state. A singleton so it survives switching modes. */
object CalcModel {
    var expr by mutableStateOf("")
    var result by mutableStateOf<String?>(null)      // shown after "="
    var resultSub by mutableStateOf<String?>(null)   // decimal under a fraction, or info text
    var error by mutableStateOf<String?>(null)
    var justEvaluated = false

    // RPN
    val stack = mutableStateListOf<BigDecimal>()
    var entry by mutableStateOf("")

    private val undo = ArrayDeque<String>()
    private val redo = ArrayDeque<String>()

    private val operators = setOf('+', '−', '×', '÷', '^', '-', '*', '/')

    private fun change(new: String) {
        if (new == expr) return
        undo.addLast(expr); if (undo.size > 100) undo.removeFirst()
        redo.clear()
        expr = new
        error = null
        result = null
        resultSub = null
    }

    fun canUndo() = undo.isNotEmpty()
    fun canRedo() = redo.isNotEmpty()
    fun undo() { if (undo.isNotEmpty()) { redo.addLast(expr); expr = undo.removeLast(); result = null; error = null; justEvaluated = false } }
    fun redo() { if (redo.isNotEmpty()) { undo.addLast(expr); expr = redo.removeLast(); result = null; error = null; justEvaluated = false } }

    /** Live preview while typing. */
    fun preview(fraction: Boolean): String? {
        if (result != null || expr.isBlank()) return null
        val v = Engine.tryEval(expr) ?: return null
        val plain = expr.trim()
        if (plain.toBigDecimalOrNull() != null) return null // just a number, no point previewing
        return if (fraction) Fmt.fraction(v) ?: Fmt.format(v) else Fmt.format(v)
    }

    fun input(s: String) {
        if (justEvaluated) {
            justEvaluated = false
            val startsWithOp = s.isNotEmpty() && (s[0] in operators || s.startsWith("^") || s == "!" || s == "%" || s.startsWith(" mod"))
            change(if (startsWithOp) "Ans$s" else s)
            return
        }
        // replace a trailing operator instead of stacking two (except minus for negatives)
        if (s.length == 1 && s[0] in "+×÷" && expr.isNotEmpty() && expr.last() in operators) {
            change(expr.dropLast(1) + s); return
        }
        change(expr + s)
    }

    fun paren() {
        val open = expr.count { it == '(' } - expr.count { it == ')' }
        val last = expr.lastOrNull()
        val useOpen = open <= 0 || last == null || last in operators || last == '('
        input(if (useOpen) "(" else ")")
    }

    fun backspace() {
        if (justEvaluated) { justEvaluated = false; change(""); return }
        if (expr.isEmpty()) return
        // delete whole function names like "sin(" at once
        val m = Regex("([a-zA-Z]+\\(|Ans| mod )$").find(expr)
        change(if (m != null) expr.substring(0, m.range.first) else expr.dropLast(1))
    }

    fun clear() { change(""); justEvaluated = false }

    fun evaluate(ctx: Context) {
        if (expr.isBlank()) return
        val store = Store.get(ctx)
        try {
            val r = Engine.execute(expr)
            store.saveVariables()
            if (r.value == null) {
                result = "✓"; resultSub = r.info
            } else {
                val dec = Fmt.format(r.value)
                val frac = if (store.fractionMode) Fmt.fraction(r.value) else null
                result = (r.info ?: "") + (frac ?: dec)
                resultSub = if (frac != null) dec else null
                HistoryDb.get(ctx).add(expr, Fmt.plain(r.value), "Calculator")
            }
            error = null
            justEvaluated = true
        } catch (e: CalcException) {
            error = e.message
        } catch (e: ArithmeticException) {
            error = "Math error"
        } catch (e: StackOverflowError) {
            error = "Too complex"
        } catch (e: Exception) {
            error = "Invalid expression"
        }
    }

    fun setExpression(s: String) { change(s); justEvaluated = false }

    // ------------------------------------------------ RPN
    fun rpnDigit(s: String) {
        if (s == "." && entry.contains('.')) return
        entry += s
    }

    private fun pushEntry(): Boolean {
        if (entry.isEmpty()) return true
        val v = try { BigDecimal(if (entry == ".") "0" else entry) } catch (_: Exception) { error = "Bad number"; return false }
        stack.add(v); entry = ""
        return true
    }

    fun rpnEnter() {
        if (entry.isEmpty()) { stack.lastOrNull()?.let { stack.add(it) } } else pushEntry()
    }

    fun rpnBack() { if (entry.isNotEmpty()) entry = entry.dropLast(1) else if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun rpnClear() { entry = ""; stack.clear(); error = null }
    fun rpnSwap() { pushEntry(); if (stack.size >= 2) { val a = stack.removeAt(stack.lastIndex); stack.add(stack.size - 1, a) } }
    fun rpnDrop() { if (entry.isNotEmpty()) entry = "" else if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun rpnPush(v: BigDecimal) { pushEntry(); stack.add(v) }

    /** op is an infix operator ("+", "^", "mod") or a function name taking 1 or 2 args. */
    fun rpnApply(op: String, arity: Int, ctx: Context) {
        if (!pushEntry()) return
        if (stack.size < arity) { error = "Need $arity value(s) on stack"; return }
        try {
            val args = List(arity) { stack[stack.size - arity + it] }
            val names = listOf("x", "y")
            val env = args.mapIndexed { i, v -> names[i] to v }.toMap()
            val src = when {
                arity == 2 && op in listOf("+", "-", "*", "/", "^", "mod") -> "x $op y"
                arity == 2 -> "$op(x, y)"
                op == "!" -> "x!"
                op == "pow10x" -> "10^x"
                op == "inv" -> "1/x"
                else -> "$op(x)"
            }
            val r = Engine.eval(src, env)
            repeat(arity) { stack.removeAt(stack.lastIndex) }
            stack.add(r)
            error = null
            Engine.vars["ans"] = r
            HistoryDb.get(ctx).add(args.joinToString(" ") { Fmt.plain(it) } + " $op", Fmt.plain(r), "RPN")
        } catch (e: CalcException) { error = e.message } catch (e: Exception) { error = "Math error" }
    }
}
