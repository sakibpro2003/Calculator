package com.bytecalc.app.engine

/**
 * Boolean logic: truth tables and minimisation (Quine–McCluskey).
 * Expression syntax: variables A–Z, NOT ! ~ ' , AND & * · , OR | + , XOR ^ , NAND, NOR, XNOR, 0, 1, parentheses.
 * Juxtaposition means AND: AB + A'C
 */
object Logic {
    private sealed class B {
        data class V(val n: Char) : B()
        data class K(val v: Boolean) : B()
        data class Not(val a: B) : B()
        data class Op(val op: String, val a: B, val b: B) : B()
    }

    private class P(src: String) {
        val t: List<String>
        var p = 0

        init {
            val out = ArrayList<String>()
            val s = src.uppercase()
            var i = 0
            val words = listOf("XNOR", "NAND", "NOR", "XOR", "AND", "OR", "NOT")
            while (i < s.length) {
                val c = s[i]
                val w = words.firstOrNull { s.startsWith(it, i) && (i + it.length >= s.length || !s[i + it.length].isLetter()) }
                when {
                    c.isWhitespace() -> i++
                    w != null -> { out += w; i += w.length }
                    c in "()'!~&|+*^·01" -> { out += c.toString(); i++ }
                    c in 'A'..'Z' -> { out += c.toString(); i++ }
                    else -> throw CalcException("Unexpected '$c'")
                }
            }
            t = out
        }

        fun peek() = t.getOrNull(p)
        fun parse(): B { val r = or(); if (p < t.size) throw CalcException("Unexpected '${t[p]}'"); return r }
        fun or(): B {
            var a = xor()
            while (peek() in listOf("OR", "|", "+", "NOR")) { val op = t[p++]; a = B.Op(if (op == "NOR") "NOR" else "OR", a, xor()) }
            return a
        }
        fun xor(): B {
            var a = and()
            while (peek() in listOf("XOR", "^", "XNOR")) { val op = t[p++]; a = B.Op(if (op == "XNOR") "XNOR" else "XOR", a, and()) }
            return a
        }
        fun startsFactor() = peek()?.let { it == "(" || it == "NOT" || it == "!" || it == "~" || it == "0" || it == "1" || (it.length == 1 && it[0] in 'A'..'Z') } == true
        fun and(): B {
            var a = not()
            while (true) {
                a = when {
                    peek() in listOf("AND", "&", "*", "·", "NAND") -> { val op = t[p++]; B.Op(if (op == "NAND") "NAND" else "AND", a, not()) }
                    startsFactor() -> B.Op("AND", a, not())
                    else -> return a
                }
            }
        }
        fun not(): B {
            if (peek() in listOf("NOT", "!", "~")) { p++; return B.Not(not()) }
            var a = atom()
            while (peek() == "'") { p++; a = B.Not(a) }
            return a
        }
        fun atom(): B {
            val k = peek() ?: throw CalcException("Incomplete")
            p++
            return when {
                k == "(" -> { val e = or(); if (peek() == ")") p++; e }
                k == "0" -> B.K(false)
                k == "1" -> B.K(true)
                k.length == 1 && k[0] in 'A'..'Z' -> B.V(k[0])
                else -> throw CalcException("Unexpected '$k'")
            }
        }
    }

    private fun ev(b: B, env: Map<Char, Boolean>): Boolean = when (b) {
        is B.V -> env[b.n] ?: false
        is B.K -> b.v
        is B.Not -> !ev(b.a, env)
        is B.Op -> {
            val x = ev(b.a, env); val y = ev(b.b, env)
            when (b.op) { "AND" -> x && y; "OR" -> x || y; "XOR" -> x != y; "NAND" -> !(x && y); "NOR" -> !(x || y); else -> x == y }
        }
    }

    private fun vars(b: B, out: MutableSet<Char>): Set<Char> {
        when (b) { is B.V -> out += b.n; is B.Not -> vars(b.a, out); is B.Op -> { vars(b.a, out); vars(b.b, out) }; else -> {} }
        return out
    }

    data class Table(val vars: List<Char>, val rows: List<Pair<List<Boolean>, Boolean>>) {
        val minterms get() = rows.mapIndexedNotNull { i, r -> if (r.second) i else null }
    }

    fun truthTable(expr: String): Table {
        val tree = P(expr).parse()
        val v = vars(tree, sortedSetOf()).toList()
        if (v.size > 8) throw CalcException("Up to 8 variables")
        val rows = (0 until (1 shl v.size)).map { m ->
            val vals = v.indices.map { (m shr (v.size - 1 - it)) and 1 == 1 }
            vals to ev(tree, v.zip(vals).toMap())
        }
        return Table(v, rows)
    }

    /** One product term of the minimal cover and the minterms it covers. */
    data class Group(val term: String, val cells: List<Int>)

    /** Quine–McCluskey prime implicants + essential/greedy cover. Variables are named A, B, C… (A = most significant bit). */
    fun groups(nVars: Int, minterms: List<Int>, dontCares: List<Int> = emptyList(), names: List<Char> = ('A'..'Z').take(nVars)): List<Group> {
        if (nVars !in 1..8) throw CalcException("Use 1 to 8 variables")
        val max = 1 shl nVars
        if ((minterms + dontCares).any { it !in 0 until max }) throw CalcException("Minterms must be 0..${max - 1}")
        if (minterms.isEmpty()) return emptyList()
        val mins = minterms.distinct().sorted()
        if ((minterms + dontCares).toSet().size == max) return listOf(Group("1", mins))

        // implicant as (value, mask) — mask bits set where the variable is eliminated
        data class Imp(val v: Int, val m: Int)
        var current = (minterms + dontCares).distinct().map { Imp(it, 0) }.toSet()
        val primes = HashSet<Imp>()
        while (current.isNotEmpty()) {
            val used = HashSet<Imp>()
            val next = HashSet<Imp>()
            val list = current.toList()
            for (i in list.indices) for (j in i + 1 until list.size) {
                val a = list[i]; val b = list[j]
                if (a.m != b.m) continue
                val diff = a.v xor b.v
                if (Integer.bitCount(diff) == 1) {
                    next += Imp(a.v and diff.inv(), a.m or diff)
                    used += a; used += b
                }
            }
            primes += list.filter { it !in used }
            current = next
        }
        fun covers(p: Imp, x: Int) = (x and p.m.inv()) == (p.v and p.m.inv())
        val remaining = mins.toMutableSet()
        val chosen = ArrayList<Imp>()
        for (x in mins) {
            val c = primes.filter { covers(it, x) }
            if (c.size == 1 && c[0] !in chosen) chosen += c[0]
        }
        chosen.forEach { p -> remaining.removeAll { covers(p, it) } }
        while (remaining.isNotEmpty()) {
            val best = primes.maxByOrNull { p -> remaining.count { covers(p, it) } * 100 - Integer.bitCount(p.m.inv() and (max - 1)) }!!
            chosen += best
            remaining.removeAll { covers(best, it) }
        }
        fun term(p: Imp) = (0 until nVars).mapNotNull { i ->
            val bit = 1 shl (nVars - 1 - i)
            if (p.m and bit != 0) null else if (p.v and bit != 0) "${names[i]}" else "${names[i]}'"
        }.joinToString("").ifEmpty { "1" }
        return chosen.map { p -> Group(term(p), mins.filter { covers(p, it) }) }
    }

    /** Minimal sum of products from minterms (+ optional don't-cares). */
    fun minimize(nVars: Int, minterms: List<Int>, dontCares: List<Int> = emptyList(), names: List<Char> = ('A'..'Z').take(nVars)): String {
        val g = groups(nVars, minterms, dontCares, names)
        return if (g.isEmpty()) "0" else g.joinToString(" + ") { it.term }
    }

    // ------------------------------------------------ Karnaugh map layout

    /** cells[r][c] holds the minterm number shown in that square. */
    data class KMapGrid(val title: String, val rowLabels: List<String>, val colLabels: List<String>, val cells: List<List<Int>>)
    data class KMapLayout(val grids: List<KMapGrid>, val rowVars: String, val colVars: String)

    /**
     * Gray-code K-map for 2–6 variables. Up to 4 variables fit one grid; 5 and 6 variables use 2 or 4 grids
     * labelled by the leading variables (e.g. A', A).
     */
    fun kmapLayout(names: List<Char>): KMapLayout {
        val n = names.size
        if (n !in 2..6) throw CalcException("K-map supports 2 to 6 variables")
        val gridVars = minOf(n, 4)
        val extra = n - gridVars
        val rowBits = gridVars / 2
        val colBits = gridVars - rowBits
        fun gray(i: Int) = i xor (i shr 1)
        fun label(v: Int, w: Int) = Integer.toBinaryString(v).padStart(w, '0')
        val rows = (0 until (1 shl rowBits)).map { gray(it) }
        val cols = (0 until (1 shl colBits)).map { gray(it) }
        val grids = (0 until (1 shl extra)).map { g ->
            val title = if (extra == 0) "" else names.take(extra).mapIndexed { i, c ->
                if ((g shr (extra - 1 - i)) and 1 == 1) "$c" else "$c'"
            }.joinToString("")
            KMapGrid(
                title, rows.map { label(it, rowBits) }, cols.map { label(it, colBits) },
                rows.map { r -> cols.map { c -> (g shl gridVars) or (r shl colBits) or c } }
            )
        }
        return KMapLayout(grids, names.subList(extra, extra + rowBits).joinToString(""), names.subList(extra + rowBits, n).joinToString(""))
    }

    fun simplify(expr: String): String {
        val t = truthTable(expr)
        if (t.vars.isEmpty()) return if (t.rows[0].second) "1" else "0"
        return minimize(t.vars.size, t.minterms, names = t.vars)
    }
}
