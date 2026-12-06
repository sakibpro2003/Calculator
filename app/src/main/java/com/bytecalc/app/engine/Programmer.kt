package com.bytecalc.app.engine

/**
 * Integer calculator for programmer mode.
 * Operators (low → high precedence): OR NOR | XOR ^ | AND NAND & | << >> >>> | + - | * / mod | NOT ~ unary -
 */
object Programmer {
    var bits: Int = 64
    var signed: Boolean = true

    fun mask(v: Long, b: Int = bits): Long = if (b == 64) v else v and ((1L shl b) - 1)

    /** Interprets a masked value as signed (two's complement) when needed. */
    fun toSigned(v: Long, b: Int = bits): Long {
        if (b == 64) return v
        val m = mask(v, b)
        return if (signed && (m shr (b - 1)) and 1L == 1L) m - (1L shl b) else m
    }

    fun toBase(v: Long, base: Int, b: Int = bits): String {
        val m = mask(v, b)
        if (base == 10) return if (signed) toSigned(m, b).toString() else java.lang.Long.toUnsignedString(m)
        return java.lang.Long.toUnsignedString(m, base).uppercase()
    }

    /** Binary with leading zeros to the word size, grouped by 4 bits. */
    fun binaryGrouped(v: Long, b: Int = bits): String {
        val s = java.lang.Long.toBinaryString(mask(v, b)).padStart(b, '0')
        return s.chunked(4).joinToString(" ")
    }

    private data class T(val type: Char, val text: String) // n number, o operator

    private fun lex(src: String, base: Int): List<T> {
        val out = ArrayList<T>()
        val s = src.replace('×', '*').replace('÷', '/').replace('−', '-').uppercase()
        var i = 0
        val words = listOf("NAND", "NOR", "XOR", "AND", "OR", "NOT", "MOD")
        while (i < s.length) {
            val c = s[i]
            if (c.isWhitespace()) { i++; continue }
            val w = words.firstOrNull { s.startsWith(it, i) }
            if (w != null) { out += T('o', w); i += w.length; continue }
            if (s.startsWith(">>>", i)) { out += T('o', ">>>"); i += 3; continue }
            if (s.startsWith("<<", i) || s.startsWith(">>", i)) { out += T('o', s.substring(i, i + 2)); i += 2; continue }
            if (c in "+-*/()&|^~") { out += T('o', c.toString()); i++; continue }
            if (Character.digit(c, 16) >= 0) {
                val st = i
                while (i < s.length && Character.digit(s[i], 16) >= 0) {
                    // stop before words like "AND" that start with a hex letter
                    if (words.any { s.startsWith(it, i) }) break
                    i++
                }
                val t = s.substring(st, i)
                if (t.any { Character.digit(it, base) < 0 }) throw CalcException("'$t' is not valid in base $base")
                out += T('n', t)
                continue
            }
            throw CalcException("Unexpected '$c'")
        }
        return out
    }

    fun eval(src: String, base: Int): Long {
        val t = lex(src, base)
        if (t.isEmpty()) return 0
        var p = 0
        fun isOp(vararg s: String) = t.getOrNull(p)?.let { it.type == 'o' && it.text in s } == true

        lateinit var orE: () -> Long
        fun primary(): Long {
            val k = t.getOrNull(p) ?: throw CalcException("Incomplete")
            p++
            return when {
                k.type == 'n' -> java.lang.Long.parseUnsignedLong(k.text, base)
                k.text == "(" -> { val v = orE(); if (isOp(")")) p++; v }
                k.text == "-" -> -primary()
                k.text == "~" || k.text == "NOT" -> primary().inv()
                else -> throw CalcException("Unexpected '${k.text}'")
            }
        }
        fun mul(): Long {
            var v = primary()
            while (isOp("*", "/", "MOD")) {
                val op = t[p++].text; val r = primary()
                v = when (op) {
                    "*" -> v * r
                    "/" -> { if (r == 0L) throw CalcException("Can't divide by 0"); toSigned(v) / toSigned(r) }
                    else -> { if (r == 0L) throw CalcException("Can't mod by 0"); toSigned(v) % toSigned(r) }
                }
            }
            return v
        }
        fun add(): Long {
            var v = mul()
            while (isOp("+", "-")) { val op = t[p++].text; val r = mul(); v = if (op == "+") v + r else v - r }
            return v
        }
        fun shift(): Long {
            var v = add()
            while (isOp("<<", ">>", ">>>")) {
                val op = t[p++].text; val r = add().toInt()
                v = when (op) {
                    "<<" -> v shl r
                    ">>" -> toSigned(v) shr r
                    else -> mask(v) ushr r
                }
            }
            return v
        }
        fun and(): Long {
            var v = shift()
            while (isOp("&", "AND", "NAND")) { val op = t[p++].text; val r = shift(); v = if (op == "NAND") (v and r).inv() else v and r }
            return v
        }
        fun xor(): Long {
            var v = and()
            while (isOp("^", "XOR")) { p++; v = v xor and() }
            return v
        }
        orE = {
            var v = xor()
            while (isOp("|", "OR", "NOR")) { val op = t[p++].text; val r = xor(); v = if (op == "NOR") (v or r).inv() else v or r }
            v
        }
        val res = orE()
        if (p < t.size) throw CalcException("Unexpected '${t[p].text}'")
        return mask(res)
    }
}
