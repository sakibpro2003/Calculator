package com.bytecalc.app.engine

import kotlin.math.*

data class Complex(val re: Double, val im: Double) {
    operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
    operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
    operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun div(o: Complex): Complex {
        val d = o.re * o.re + o.im * o.im
        if (d == 0.0) throw CalcException("Can't divide by 0")
        return Complex((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
    }
    val abs get() = hypot(re, im)
    val arg get() = atan2(im, re)
    fun conj() = Complex(re, -im)
    fun pow(n: Double): Complex {
        if (abs == 0.0) return Complex(0.0, 0.0)
        val r = abs.pow(n); val t = arg * n
        return Complex(r * cos(t), r * sin(t))
    }
    fun sqrt(): Complex = pow(0.5)

    fun text(): String {
        val r = clean(re); val i = clean(im)
        return when {
            i == 0.0 -> Fmt.d(r)
            r == 0.0 -> Fmt.d(i) + "i"
            i < 0 -> Fmt.d(r) + " − " + Fmt.d(-i) + "i"
            else -> Fmt.d(r) + " + " + Fmt.d(i) + "i"
        }
    }

    fun polarText(deg: Boolean = true): String {
        val a = if (deg) Math.toDegrees(arg) else arg
        return Fmt.d(abs) + " ∠ " + Fmt.d(clean(a)) + if (deg) "°" else " rad"
    }

    companion object {
        fun clean(x: Double) = if (kotlin.math.abs(x) < 1e-12) 0.0 else x
        fun polar(r: Double, theta: Double) = Complex(r * cos(theta), r * sin(theta))
    }
}

object MatrixMath {
    fun add(a: Array<DoubleArray>, b: Array<DoubleArray>, sign: Double = 1.0): Array<DoubleArray> {
        if (a.size != b.size || a[0].size != b[0].size) throw CalcException("Sizes must match")
        return Array(a.size) { i -> DoubleArray(a[0].size) { j -> a[i][j] + sign * b[i][j] } }
    }

    fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
        if (a[0].size != b.size) throw CalcException("A columns must equal B rows")
        return Array(a.size) { i -> DoubleArray(b[0].size) { j -> (b.indices).sumOf { k -> a[i][k] * b[k][j] } } }
    }

    fun transpose(a: Array<DoubleArray>) = Array(a[0].size) { j -> DoubleArray(a.size) { i -> a[i][j] } }

    fun det(m: Array<DoubleArray>): Double {
        if (m.size != m[0].size) throw CalcException("Matrix must be square")
        val a = m.map { it.copyOf() }.toTypedArray()
        val n = a.size
        var d = 1.0
        for (c in 0 until n) {
            var piv = c
            for (r in c + 1 until n) if (abs(a[r][c]) > abs(a[piv][c])) piv = r
            if (abs(a[piv][c]) < 1e-14) return 0.0
            if (piv != c) { val t = a[piv]; a[piv] = a[c]; a[c] = t; d = -d }
            d *= a[c][c]
            for (r in c + 1 until n) {
                val f = a[r][c] / a[c][c]
                for (k in c until n) a[r][k] -= f * a[c][k]
            }
        }
        return d
    }

    fun inverse(m: Array<DoubleArray>): Array<DoubleArray> {
        val n = m.size
        if (n != m[0].size) throw CalcException("Matrix must be square")
        val a = Array(n) { i -> DoubleArray(2 * n) { j -> if (j < n) m[i][j] else if (j - n == i) 1.0 else 0.0 } }
        for (c in 0 until n) {
            var piv = c
            for (r in c + 1 until n) if (abs(a[r][c]) > abs(a[piv][c])) piv = r
            if (abs(a[piv][c]) < 1e-14) throw CalcException("Matrix is singular (no inverse)")
            val t = a[piv]; a[piv] = a[c]; a[c] = t
            val p = a[c][c]
            for (k in 0 until 2 * n) a[c][k] /= p
            for (r in 0 until n) if (r != c) {
                val f = a[r][c]
                for (k in 0 until 2 * n) a[r][k] -= f * a[c][k]
            }
        }
        return Array(n) { i -> DoubleArray(n) { j -> a[i][j + n] } }
    }

    /** Solves A·x = b with Gaussian elimination. */
    fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val inv = inverse(a)
        return DoubleArray(b.size) { i -> b.indices.sumOf { j -> inv[i][j] * b[j] } }
    }
}

object Poly {
    /** All complex roots of a polynomial with coefficients from highest degree down (Durand–Kerner). */
    fun roots(coef: DoubleArray): List<Complex> {
        var c = coef.toList().dropWhile { it == 0.0 }
        if (c.size < 2) throw CalcException("Leading coefficient can't be 0")
        val lead = c[0]
        c = c.map { it / lead }
        val n = c.size - 1
        if (n == 1) return listOf(Complex(-c[1], 0.0))
        if (n == 2) { // exact quadratic
            val b = c[1]; val cc = c[2]
            val d = b * b - 4 * cc
            return if (d >= 0) {
                val s = sqrt(d)
                val r1 = (-b - sign(b).let { if (it == 0.0) 1.0 else it } * s) / 2
                val r2 = if (r1 != 0.0) cc / r1 else (-b + s) / 2
                listOf(Complex(r1, 0.0), Complex(r2, 0.0)).sortedBy { it.re }
            } else listOf(Complex(-b / 2, -sqrt(-d) / 2), Complex(-b / 2, sqrt(-d) / 2))
        }
        var z = List(n) { k -> Complex(0.4, 0.9).pow(k.toDouble()) }
        fun p(x: Complex): Complex { var r = Complex(1.0, 0.0); for (i in 1..n) r = r * x + Complex(c[i], 0.0); return r }
        repeat(500) {
            val next = z.mapIndexed { i, zi ->
                var den = Complex(1.0, 0.0)
                z.forEachIndexed { j, zj -> if (i != j) den = den * (zi - zj) }
                zi - p(zi) / den
            }
            val done = next.zip(z).all { (a, b) -> (a - b).abs < 1e-14 }
            z = next
            if (done) return@repeat
        }
        return z.map { Complex(Complex.clean(it.re), if (abs(it.im) < 1e-9) 0.0 else it.im) }.sortedWith(compareBy({ it.re }, { it.im }))
    }
}

data class StatsResult(val lines: List<Pair<String, String>>)

object Stats {
    fun parseList(s: String): List<Double> =
        s.split(Regex("[,;\\s]+")).filter { it.isNotBlank() }.map {
            it.toDoubleOrNull() ?: Engine.eval(it).toDouble()
        }

    fun describe(x: List<Double>): StatsResult {
        if (x.isEmpty()) throw CalcException("Enter some numbers")
        val n = x.size
        val sorted = x.sorted()
        val sum = x.sum()
        val mean = sum / n
        val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2
        val freq = x.groupingBy { it }.eachCount()
        val maxF = freq.values.max()
        val mode = if (maxF == 1) "none" else freq.filter { it.value == maxF }.keys.sorted().joinToString(", ") { Fmt.d(it) }
        val ss = x.sumOf { (it - mean) * (it - mean) }
        val popVar = ss / n
        val sampVar = if (n > 1) ss / (n - 1) else Double.NaN
        fun q(p: Double): Double { val pos = p * (n - 1); val lo = floor(pos).toInt(); val hi = ceil(pos).toInt(); return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo) }
        return StatsResult(listOf(
            "Count (n)" to n.toString(), "Sum" to Fmt.d(sum), "Mean" to Fmt.d(mean), "Median" to Fmt.d(median),
            "Mode" to mode, "Min" to Fmt.d(sorted.first()), "Max" to Fmt.d(sorted.last()),
            "Range" to Fmt.d(sorted.last() - sorted.first()), "Q1" to Fmt.d(q(0.25)), "Q3" to Fmt.d(q(0.75)),
            "Variance (population σ²)" to Fmt.d(popVar), "Variance (sample s²)" to Fmt.d(sampVar),
            "Std dev (population σ)" to Fmt.d(sqrt(popVar)), "Std dev (sample s)" to Fmt.d(sqrt(sampVar)),
            "Sum of squares" to Fmt.d(x.sumOf { it * it }), "Geometric mean" to if (x.all { it > 0 }) Fmt.d(exp(x.sumOf { ln(it) } / n)) else "—"
        ))
    }

    fun regression(xs: List<Double>, ys: List<Double>): StatsResult {
        if (xs.size != ys.size || xs.size < 2) throw CalcException("Need at least 2 matching x, y values")
        val n = xs.size
        val mx = xs.average(); val my = ys.average()
        val sxy = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        val syy = ys.sumOf { (it - my) * (it - my) }
        if (sxx == 0.0) throw CalcException("All x values are the same")
        val b = sxy / sxx
        val a = my - b * mx
        val r = if (syy == 0.0) Double.NaN else sxy / sqrt(sxx * syy)
        return StatsResult(listOf(
            "Line" to "y = ${Fmt.d(a)} + ${Fmt.d(b)}x", "Slope (b)" to Fmt.d(b), "Intercept (a)" to Fmt.d(a),
            "Correlation (r)" to Fmt.d(r), "r²" to Fmt.d(r * r), "n" to n.toString(),
            "Mean x" to Fmt.d(mx), "Mean y" to Fmt.d(my)
        ))
    }
}
