package com.bytecalc.app.engine

import java.math.BigDecimal

/** Thrown for any user-facing calculation error. The message is shown on screen. */
class CalcException(msg: String) : Exception(msg)

/** Expression tree. Parsed once, evaluated many times (graphing, calculus, custom functions). */
sealed class Node {
    data class Num(val v: BigDecimal) : Node()
    data class Var(val name: String) : Node()
    data class Neg(val a: Node) : Node()
    /** op: + - * / ^ and 'm' for mod */
    data class Bin(val op: Char, val a: Node, val b: Node) : Node()
    data class Fact(val a: Node) : Node()
    data class Pct(val a: Node) : Node()
    data class Call(val name: String, val args: List<Node>) : Node()
}

private data class Tok(val type: Char, val text: String) // n = number, i = identifier, o = operator

/** Turns display symbols into parser-friendly text. */
fun normalizeExpr(s: String): String = s
    .replace('×', '*').replace('÷', '/').replace('−', '-').replace('–', '-')
    .replace("π", "pi").replace("²", "^2").replace("³", "^3").replace("⁻¹", "^(-1)")

private fun lex(src: String): List<Tok> {
    val s = normalizeExpr(src)
    val out = ArrayList<Tok>()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c.isWhitespace() -> i++
            c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                // scientific notation: 1.5E3, 2E-4 (capital E only, lowercase e is Euler's number)
                if (i < s.length && s[i] == 'E') {
                    var j = i + 1
                    if (j < s.length && (s[j] == '+' || s[j] == '-')) j++
                    if (j < s.length && s[j].isDigit()) {
                        while (j < s.length && s[j].isDigit()) j++
                        i = j
                    }
                }
                val t = s.substring(start, i)
                if (t.count { it == '.' } > 1) throw CalcException("Bad number")
                out += Tok('n', t)
            }
            c.isLetter() || c == '_' -> {
                val start = i
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                out += Tok('i', s.substring(start, i).lowercase())
            }
            c in "+-*/^!%(),=√" -> { out += Tok('o', c.toString()); i++ }
            else -> throw CalcException("Unexpected '$c'")
        }
    }
    return out
}

private class Parser(private val t: List<Tok>) {
    var p = 0
    fun peek(): Tok? = t.getOrNull(p)
    fun isOp(s: String) = peek()?.let { it.type == 'o' && it.text == s } == true
    fun startsPrimary(): Boolean {
        val k = peek() ?: return false
        return k.type == 'n' || (k.type == 'i' && k.text != "mod") ||
            (k.type == 'o' && (k.text == "(" || k.text == "√"))
    }

    fun parseAll(): Node {
        if (t.isEmpty()) throw CalcException("Empty")
        val n = expr()
        if (p < t.size) throw CalcException("Unexpected '${t[p].text}'")
        return n
    }

    fun expr(): Node {
        var left = term()
        while (isOp("+") || isOp("-")) {
            val op = t[p++].text[0]
            left = Node.Bin(op, left, term())
        }
        return left
    }

    fun term(): Node {
        var left = unary()
        while (true) {
            left = when {
                isOp("*") -> { p++; Node.Bin('*', left, unary()) }
                isOp("/") -> { p++; Node.Bin('/', left, unary()) }
                peek()?.let { it.type == 'i' && it.text == "mod" } == true -> { p++; Node.Bin('m', left, unary()) }
                startsPrimary() -> Node.Bin('*', left, unary()) // implicit multiplication: 2π, 3(4), 2sin(30)
                else -> return left
            }
        }
    }

    fun unary(): Node = when {
        isOp("-") -> { p++; Node.Neg(unary()) }
        isOp("+") -> { p++; unary() }
        else -> power()
    }

    fun power(): Node {
        val base = postfix()
        if (isOp("^")) { p++; return Node.Bin('^', base, unary()) }
        return base
    }

    fun postfix(): Node {
        var n = primary()
        while (true) {
            n = when {
                isOp("!") -> { p++; Node.Fact(n) }
                isOp("%") -> { p++; Node.Pct(n) }
                else -> return n
            }
        }
    }

    fun closeParen() {
        if (isOp(")")) p++
        else if (p < t.size) throw CalcException("Missing )")
        // at end of input a missing ')' is auto-closed
    }

    fun primary(): Node {
        val k = peek() ?: throw CalcException("Incomplete")
        when {
            k.type == 'n' -> { p++; return Node.Num(BigDecimal(k.text)) }
            k.type == 'o' && k.text == "(" -> { p++; val e = expr(); closeParen(); return e }
            k.type == 'o' && k.text == "√" -> { p++; return Node.Call("sqrt", listOf(unary())) }
            k.type == 'i' -> {
                p++
                if (isOp("(")) {
                    p++
                    val args = ArrayList<Node>()
                    if (!isOp(")") && p < t.size) {
                        args += expr()
                        while (isOp(",")) { p++; args += expr() }
                    }
                    closeParen()
                    return Node.Call(k.text, args)
                }
                return Node.Var(k.text)
            }
            else -> throw CalcException("Unexpected '${k.text}'")
        }
    }
}

fun parseExpression(src: String): Node = Parser(lex(src)).parseAll()

/** Names of all variables used in a tree (used by the graph and calculus helpers). */
fun Node.variables(out: MutableSet<String> = mutableSetOf()): Set<String> {
    when (this) {
        is Node.Var -> out += name
        is Node.Neg -> a.variables(out)
        is Node.Bin -> { a.variables(out); b.variables(out) }
        is Node.Fact -> a.variables(out)
        is Node.Pct -> a.variables(out)
        is Node.Call -> args.forEach { it.variables(out) }
        is Node.Num -> {}
    }
    return out
}
