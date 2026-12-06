package com.bytecalc.app.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.*

enum class AngleMode { DEG, RAD, GRAD }

data class UserFunc(val name: String, val params: List<String>, val body: Node, val source: String)

/** Result of running one line: a value, or a definition/assignment message. */
data class ExecResult(val value: BigDecimal?, val info: String? = null)

/**
 * The calculation core. Basic arithmetic is exact (BigDecimal, 34 digits), so 0.1 + 0.2 = 0.3.
 * Transcendental functions (sin, ln, ...) use double precision and are rounded to 15 digits.
 */
object Engine {
    val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val MC15 = MathContext(15, RoundingMode.HALF_EVEN)

    @Volatile var angle: AngleMode = AngleMode.DEG
    val vars: MutableMap<String, BigDecimal> = mutableMapOf("ans" to BigDecimal.ZERO)
    val userFuncs: MutableMap<String, UserFunc> = linkedMapOf()

    val constants: Map<String, Double> = mapOf(
        "pi" to PI, "e" to E, "phi" to (1 + sqrt(5.0)) / 2, "tau" to 2 * PI
    )

    val builtinFunctions = listOf(
        "sin", "cos", "tan", "sec", "csc", "cot", "asin", "acos", "atan", "sinh", "cosh", "tanh",
        "asinh", "acosh", "atanh", "ln", "log", "log2", "log10", "exp", "sqrt", "cbrt", "root",
        "abs", "floor", "ceil", "round", "sign", "ncr", "npr", "gcd", "lcm", "isprime", "min", "max",
        "rand", "deriv", "integ", "sum", "prod", "mod"
    )

    private var depth = 0

    // ------------------------------------------------------------------ public API

    /** Evaluates an expression (no assignments). */
    fun eval(input: String, env: Map<String, BigDecimal> = emptyMap()): BigDecimal =
        eval(parseExpression(input), env)

    /** Runs a line that may be an expression, `x = expr`, or `f(x, y) = expr`. Updates `ans`. */
    fun execute(input: String, setAns: Boolean = true): ExecResult {
        val line = input.trim()
        val fn = Regex("^([a-zA-Z_]\\w*)\\s*\\(([a-zA-Z_,\\s]*)\\)\\s*=(.+)$").find(line)
        if (fn != null) {
            val name = fn.groupValues[1].lowercase()
            if (name in builtinFunctions) throw CalcException("'$name' is built in")
            val params = fn.groupValues[2].split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val body = parseExpression(fn.groupValues[3])
            userFuncs[name] = UserFunc(name, params, body, line)
            return ExecResult(null, "Defined $name(${params.joinToString(", ")})")
        }
        val asg = Regex("^([a-zA-Z_]\\w*)\\s*=(.+)$").find(line)
        if (asg != null) {
            val name = asg.groupValues[1].lowercase()
            if (name in constants || name in builtinFunctions) throw CalcException("'$name' is reserved")
            val v = eval(asg.groupValues[2])
            vars[name] = v
            if (setAns) vars["ans"] = v
            return ExecResult(v, "$name = ")
        }
        val v = eval(line)
        if (setAns) vars["ans"] = v
        return ExecResult(v)
    }

    /** Silent evaluation for live preview; returns null on any error. */
    fun tryEval(input: String): BigDecimal? = try {
        if (input.isBlank()) null else {
            val l = input.trim()
            if (Regex("^[a-zA-Z_]\\w*\\s*(\\([^)]*\\))?\\s*=").containsMatchIn(l)) null else eval(l)
        }
    } catch (_: Exception) { null } catch (_: StackOverflowError) { null }

    // ------------------------------------------------------------------ exact evaluation

    fun eval(n: Node, env: Map<String, BigDecimal>): BigDecimal = when (n) {
        is Node.Num -> n.v
        is Node.Var -> lookup(n.name, env)
        is Node.Neg -> eval(n.a, env).negate()
        is Node.Pct -> eval(n.a, env).divide(BigDecimal(100), MC)
        is Node.Fact -> factorial(eval(n.a, env))
        is Node.Bin -> bin(n, env)
        is Node.Call -> call(n, env)
    }

    private fun lookup(name: String, env: Map<String, BigDecimal>): BigDecimal {
        env[name]?.let { return it }
        vars[name]?.let { return it }
        constants[name]?.let { return BigDecimal(it, MC15) }
        throw CalcException("Unknown '$name'")
    }

    private fun bin(n: Node.Bin, env: Map<String, BigDecimal>): BigDecimal {
        val a = eval(n.a, env)
        // 200 + 10% = 220 ; 200 - 10% = 180
        if ((n.op == '+' || n.op == '-') && n.b is Node.Pct) {
            val pct = a.multiply(eval(n.b.a, env)).divide(BigDecimal(100), MC)
            return if (n.op == '+') a.add(pct, MC) else a.subtract(pct, MC)
        }
        val b = eval(n.b, env)
        return when (n.op) {
            '+' -> a.add(b, MC)
            '-' -> a.subtract(b, MC)
            '*' -> a.multiply(b, MC)
            '/' -> { if (b.signum() == 0) throw CalcException("Can't divide by 0"); a.divide(b, MC) }
            'm' -> {
                if (b.signum() == 0) throw CalcException("Can't mod by 0")
                var r = a.remainder(b, MC)
                if (r.signum() != 0 && r.signum() != b.signum()) r = r.add(b)
                r
            }
            '^' -> pow(a, b)
            else -> throw CalcException("Bad operator")
        }
    }

    fun pow(a: BigDecimal, b: BigDecimal): BigDecimal {
        if (isInt(b) && b.abs() <= BigDecimal(9999)) {
            val e = b.toInt()
            if (a.signum() == 0 && e < 0) throw CalcException("Can't divide by 0")
            return a.pow(e, MC)
        }
        return fromD(Math.pow(a.toDouble(), b.toDouble()))
    }

    private fun factorial(x: BigDecimal): BigDecimal {
        if (!isInt(x) || x.signum() < 0) {
            // gamma function for non-integers
            return fromD(gamma(x.toDouble() + 1))
        }
        val k = x.toInt()
        if (k > 3000) throw CalcException("Too large")
        var r = BigInteger.ONE
        for (i in 2..k) r = r.multiply(BigInteger.valueOf(i.toLong()))
        return BigDecimal(r)
    }

    private fun args(n: Node.Call, count: IntRange) {
        if (n.args.size !in count) throw CalcException("${n.name}() needs ${count.first}${if (count.last != count.first) "-${count.last}" else ""} value(s)")
    }

    private fun call(n: Node.Call, env: Map<String, BigDecimal>): BigDecimal {
        userFuncs[n.name]?.let { f ->
            if (n.args.size != f.params.size) throw CalcException("${f.name}() needs ${f.params.size} value(s)")
            if (depth > 200) throw CalcException("Too deep")
            val local = HashMap(env)
            f.params.forEachIndexed { i, p -> local[p] = eval(n.args[i], env) }
            depth++
            try { return eval(f.body, local) } finally { depth-- }
        }
        val name = n.name
        if (name == "deriv" || name == "integ") {
            // calculus is always done in radians
            val saved = angle
            angle = AngleMode.RAD
            try { return calculus(n, env) } finally { angle = saved }
        }
        when (name) {
            "sum", "prod" -> { // sum(f(k), k, from, to)
                args(n, 4..4)
                val v = varName(n.args[1])
                val from = eval(n.args[2], env).toBigInteger()
                val to = eval(n.args[3], env).toBigInteger()
                if (to.subtract(from) > BigInteger.valueOf(100000)) throw CalcException("Range too large")
                var acc = if (name == "sum") BigDecimal.ZERO else BigDecimal.ONE
                var k = from
                val local = HashMap(env)
                while (k <= to) {
                    local[v] = BigDecimal(k)
                    val x = eval(n.args[0], local)
                    acc = if (name == "sum") acc.add(x, MC) else acc.multiply(x, MC)
                    k = k.add(BigInteger.ONE)
                }
                return acc
            }
        }
        val a = n.args.map { eval(it, env) }
        fun one(): BigDecimal { args(n, 1..1); return a[0] }
        return when (name) {
            "sqrt" -> { val x = one(); if (x.signum() < 0) throw CalcException("√ of negative"); sqrtExact(x) }
            "abs" -> one().abs()
            "floor" -> one().setScale(0, RoundingMode.FLOOR)
            "ceil" -> one().setScale(0, RoundingMode.CEILING)
            "round" -> { args(n, 1..2); a[0].setScale(if (a.size > 1) a[1].toInt() else 0, RoundingMode.HALF_UP) }
            "sign" -> BigDecimal(one().signum())
            "min" -> { if (a.isEmpty()) throw CalcException("min() needs values"); a.minOrNull()!! }
            "max" -> { if (a.isEmpty()) throw CalcException("max() needs values"); a.maxOrNull()!! }
            "ncr", "npr" -> {
                args(n, 2..2)
                if (!isInt(a[0]) || !isInt(a[1]) || a[1].signum() < 0 || a[0] < a[1]) throw CalcException("Invalid n, r")
                val nn = a[0].toInt(); val r = a[1].toInt()
                if (nn > 5000) throw CalcException("Too large")
                var res = BigInteger.ONE
                for (i in 0 until r) res = res.multiply(BigInteger.valueOf((nn - i).toLong()))
                if (name == "ncr") for (i in 2..r) res = res.divide(BigInteger.valueOf(i.toLong()))
                BigDecimal(res)
            }
            "gcd", "lcm" -> {
                if (a.size < 2 || a.any { !isInt(it) }) throw CalcException("$name() needs whole numbers")
                val ints = a.map { it.toBigInteger().abs() }
                val r = if (name == "gcd") ints.reduce { x, y -> x.gcd(y) }
                else ints.reduce { x, y -> if (x.signum() == 0 || y.signum() == 0) BigInteger.ZERO else x.multiply(y).divide(x.gcd(y)) }
                BigDecimal(r)
            }
            "isprime" -> {
                val x = one()
                if (!isInt(x)) BigDecimal.ZERO
                else if (x.toBigInteger().isProbablePrime(40)) BigDecimal.ONE else BigDecimal.ZERO
            }
            "rand" -> BigDecimal(Math.random(), MC15)
            else -> {
                if (name in constants) throw CalcException("'$name' is a constant")
                fromD(fnD(name, a.map { it.toDouble() }.toDoubleArray()), 15, name in trigNames)
            }
        }
    }

    private fun calculus(n: Node.Call, env: Map<String, BigDecimal>): BigDecimal = when (n.name) {
            "deriv" -> { // deriv(f(x), x, at)
                args(n, 3..3)
                val v = varName(n.args[1])
                val at = eval(n.args[2], env).toDouble()
                val dEnv = toDoubleEnv(env)
                val h = 1e-5 * max(1.0, abs(at))
                val f1 = evalD(n.args[0], dEnv + (v to at + h))
                val f0 = evalD(n.args[0], dEnv + (v to at - h))
                fromD((f1 - f0) / (2 * h), 10)
            }
            "integ" -> { // integ(f(x), x, a, b) — Simpson's rule
                args(n, 4..4)
                val v = varName(n.args[1])
                val a = eval(n.args[2], env).toDouble()
                val b = eval(n.args[3], env).toDouble()
                val dEnv = toDoubleEnv(env)
                val steps = 2000
                val h = (b - a) / steps
                var s = evalD(n.args[0], dEnv + (v to a)) + evalD(n.args[0], dEnv + (v to b))
                for (i in 1 until steps) {
                    s += (if (i % 2 == 1) 4 else 2) * evalD(n.args[0], dEnv + (v to a + i * h))
                }
                fromD(s * h / 3, 12)
            }
            else -> throw CalcException("Unknown")
    }

    private val trigNames = setOf("sin", "cos", "tan", "sec", "csc", "cot")

    private fun varName(n: Node): String = (n as? Node.Var)?.name ?: throw CalcException("Expected a variable name")

    private fun toDoubleEnv(env: Map<String, BigDecimal>): Map<String, Double> = env.mapValues { it.value.toDouble() }

    // ------------------------------------------------------------------ double evaluation (graphs, calculus)

    fun evalD(n: Node, env: Map<String, Double>): Double = when (n) {
        is Node.Num -> n.v.toDouble()
        is Node.Var -> env[n.name] ?: vars[n.name]?.toDouble() ?: constants[n.name] ?: throw CalcException("Unknown '${n.name}'")
        is Node.Neg -> -evalD(n.a, env)
        is Node.Pct -> evalD(n.a, env) / 100
        is Node.Fact -> gamma(evalD(n.a, env) + 1)
        is Node.Bin -> {
            val a = evalD(n.a, env)
            if ((n.op == '+' || n.op == '-') && n.b is Node.Pct) {
                val p = a * evalD(n.b.a, env) / 100
                if (n.op == '+') a + p else a - p
            } else {
                val b = evalD(n.b, env)
                when (n.op) {
                    '+' -> a + b; '-' -> a - b; '*' -> a * b; '/' -> a / b
                    '^' -> Math.pow(a, b)
                    'm' -> { val r = a % b; if (r != 0.0 && sign(r) != sign(b)) r + b else r }
                    else -> Double.NaN
                }
            }
        }
        is Node.Call -> {
            val f = userFuncs[n.name]
            if (f != null) {
                if (depth > 200) Double.NaN else {
                    val local = HashMap(env)
                    f.params.forEachIndexed { i, p -> local[p] = n.args.getOrNull(i)?.let { evalD(it, env) } ?: Double.NaN }
                    depth++
                    try { evalD(f.body, local) } finally { depth-- }
                }
            } else when (n.name) {
                "deriv", "integ", "sum", "prod", "ncr", "npr", "gcd", "lcm", "isprime", "round" ->
                    try { eval(n, env.mapValues { BigDecimal(it.value) }).toDouble() } catch (_: Exception) { Double.NaN }
                else -> fnD(n.name, DoubleArray(n.args.size) { evalD(n.args[it], env) })
            }
        }
    }

    private fun toRad(x: Double) = when (angle) { AngleMode.DEG -> Math.toRadians(x); AngleMode.RAD -> x; AngleMode.GRAD -> x * PI / 200 }
    private fun fromRad(x: Double) = when (angle) { AngleMode.DEG -> Math.toDegrees(x); AngleMode.RAD -> x; AngleMode.GRAD -> x * 200 / PI }

    private fun need(name: String, a: DoubleArray, n: Int) {
        if (a.size != n) throw CalcException("$name() needs $n value(s)")
    }

    /** All functions in double precision. */
    fun fnD(name: String, a: DoubleArray): Double {
        fun x(): Double { need(name, a, 1); return a[0] }
        return when (name) {
            "sin" -> sin(toRad(x()))
            "cos" -> cos(toRad(x()))
            "tan" -> {
                val r = toRad(x())
                if (abs(cos(r)) < 1e-15) throw CalcException("tan undefined") else tan(r)
            }
            "sec" -> 1 / cos(toRad(x()))
            "csc" -> 1 / sin(toRad(x()))
            "cot" -> 1 / tan(toRad(x()))
            "asin" -> fromRad(asin(x()))
            "acos" -> fromRad(acos(x()))
            "atan" -> if (a.size == 2) fromRad(atan2(a[0], a[1])) else fromRad(atan(x()))
            "sinh" -> sinh(x()); "cosh" -> cosh(x()); "tanh" -> tanh(x())
            "asinh" -> asinh(x()); "acosh" -> acosh(x()); "atanh" -> atanh(x())
            "ln" -> ln(x())
            "log" -> if (a.size == 2) ln(a[0]) / ln(a[1]) else log10(x())
            "log10" -> log10(x())
            "log2" -> log2(x())
            "exp" -> exp(x())
            "sqrt" -> sqrt(x())
            "cbrt" -> cbrt(x())
            "root" -> { need(name, a, 2); val (v, k) = a[0] to a[1]; if (v < 0 && k % 2 == 1.0) -Math.pow(-v, 1 / k) else Math.pow(v, 1 / k) }
            "abs" -> abs(x())
            "floor" -> floor(x()); "ceil" -> ceil(x())
            "sign" -> sign(x())
            "min" -> a.minOrNull() ?: Double.NaN
            "max" -> a.maxOrNull() ?: Double.NaN
            "rand" -> Math.random()
            else -> throw CalcException("Unknown function '$name'")
        }
    }

    // ------------------------------------------------------------------ helpers

    fun isInt(x: BigDecimal): Boolean = x.signum() == 0 || x.stripTrailingZeros().scale() <= 0

    /** Converts a double result to BigDecimal, rounding away floating-point noise. */
    fun fromD(d: Double, digits: Int = 15, trig: Boolean = false): BigDecimal {
        if (d.isNaN()) throw CalcException("Math error")
        if (d.isInfinite()) throw CalcException("Result too large")
        if (trig && abs(d) < 1e-14) return BigDecimal.ZERO
        return BigDecimal(d).round(MathContext(digits, RoundingMode.HALF_EVEN))
    }

    /** Exact square root via Newton's method (BigDecimal.sqrt needs Android 13). */
    fun sqrtExact(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return BigDecimal.ZERO
        var g = BigDecimal(sqrt(x.toDouble()), MC)
        if (g.signum() == 0) g = BigDecimal.ONE
        val two = BigDecimal(2)
        repeat(8) { g = g.add(x.divide(g, MC), MC).divide(two, MC) }
        // snap perfect squares like √16 = 4 exactly
        val r = g.round(MathContext(30))
        val rs = r.setScale(0, RoundingMode.HALF_UP)
        return if (rs.multiply(rs).compareTo(x) == 0) rs else r
    }

    /** Lanczos gamma approximation, used for non-integer factorials. */
    fun gamma(x: Double): Double {
        if (x < 0.5) return PI / (sin(PI * x) * gamma(1 - x))
        val g = 7.0
        val c = doubleArrayOf(0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7)
        val xx = x - 1
        var s = c[0]
        for (i in 1 until 9) s += c[i] / (xx + i)
        val t = xx + g + 0.5
        return sqrt(2 * PI) * Math.pow(t, xx + 0.5) * exp(-t) * s
    }

    /** Cleans pasted text: "৳1,25,000", "1.5k", "$ 2,000.50", "3 lakh". */
    fun cleanPaste(raw: String): String {
        var s = raw.trim()
            .replace(Regex("[৳$€£₹¥]|\\b(BDT|USD|Tk|tk)\\b"), "")
            .replace('×', '*').replace('÷', '/').replace('−', '-')
        s = Regex("(\\d),(?=\\d)").replace(s) { it.groupValues[1] }
        s = Regex("(\\d+(?:\\.\\d+)?)\\s*(k|K|mn|lakh|lac|crore|cr)\\b").replace(s) { m ->
            val mult = when (m.groupValues[2]) { "k", "K" -> "1000"; "mn" -> "1000000"; "lakh", "lac" -> "100000"; else -> "10000000" }
            BigDecimal(m.groupValues[1]).multiply(BigDecimal(mult)).stripTrailingZeros().toPlainString()
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }
}
