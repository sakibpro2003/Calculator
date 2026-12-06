package com.bytecalc.app.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor

enum class Grouping { INTERNATIONAL, LAKH, NONE }

object Fmt {
    // user settings (set from Settings)
    var decimals: Int = -1          // -1 = automatic
    var grouping: Grouping = Grouping.INTERNATIONAL
    var engineering: Boolean = false

    private val siPrefixes = mapOf(
        -15 to "f", -12 to "p", -9 to "n", -6 to "µ", -3 to "m", 0 to "",
        3 to "k", 6 to "M", 9 to "G", 12 to "T", 15 to "P"
    )

    fun format(v: BigDecimal, dec: Int = decimals, grp: Grouping = grouping, eng: Boolean = engineering): String {
        if (v.signum() == 0) return "0"
        val abs = v.abs()
        if (eng) engineering(v)?.let { return it }
        if (abs >= BigDecimal("1E15") || abs < BigDecimal("1E-9")) return scientific(v)
        val r = if (dec >= 0) v.setScale(dec, RoundingMode.HALF_UP)
        else v.round(MathContext(15, RoundingMode.HALF_EVEN)).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }
        return group(r.toPlainString(), grp)
    }

    fun scientific(v: BigDecimal): String {
        val r = v.round(MathContext(12, RoundingMode.HALF_EVEN))
        val exp = r.precision() - r.scale() - 1
        val mant = r.movePointLeft(exp).stripTrailingZeros().toPlainString()
        return "${mant}E$exp"
    }

    /** Engineering notation with SI prefixes: 12500 → 12.5 k, 0.0047 → 4.7 m */
    private fun engineering(v: BigDecimal): String? {
        val d = v.toDouble()
        if (d == 0.0) return "0"
        val e = floor(kotlin.math.log10(abs(d))).toInt()
        val e3 = Math.floorDiv(e, 3) * 3
        if (e3 == 0) return null
        val prefix = siPrefixes[e3] ?: return null
        val m = v.movePointLeft(e3).round(MathContext(10)).stripTrailingZeros().toPlainString()
        return "$m $prefix"
    }

    fun group(plain: String, grp: Grouping): String {
        if (grp == Grouping.NONE) return plain
        val neg = plain.startsWith("-")
        val body = if (neg) plain.substring(1) else plain
        val dot = body.indexOf('.')
        val intPart = if (dot >= 0) body.substring(0, dot) else body
        val frac = if (dot >= 0) body.substring(dot) else ""
        val sb = StringBuilder()
        if (grp == Grouping.INTERNATIONAL || intPart.length <= 3) {
            intPart.reversed().forEachIndexed { i, c -> if (i > 0 && i % 3 == 0) sb.append(','); sb.append(c) }
            sb.reverse()
        } else {
            // Indian / Bangladeshi system: 1,25,00,000
            val last3 = intPart.takeLast(3)
            val rest = intPart.dropLast(3)
            val parts = ArrayList<String>()
            var r = rest
            while (r.length > 2) { parts.add(0, r.takeLast(2)); r = r.dropLast(2) }
            if (r.isNotEmpty()) parts.add(0, r)
            sb.append(parts.joinToString(",")).append(',').append(last3)
        }
        return (if (neg) "-" else "") + sb + frac
    }

    /** Best rational approximation; returns "3/4" or "1 2/3", or null when not a neat fraction. */
    fun fraction(v: BigDecimal, mixed: Boolean = true, maxDen: Long = 100000): String? {
        if (Engine.isInt(v)) return null
        val x = v.toDouble()
        val sign = if (x < 0) "-" else ""
        val ax = abs(x)
        var h0 = 0L; var h1 = 1L; var k0 = 1L; var k1 = 0L
        var b = ax
        for (i in 0 until 40) {
            val a = floor(b).toLong()
            val h2 = a * h1 + h0; val k2 = a * k1 + k0
            if (k2 > maxDen) break
            h0 = h1; h1 = h2; k0 = k1; k1 = k2
            if (abs(ax - h1.toDouble() / k1) < 1e-12 * ax.coerceAtLeast(1.0)) break
            val f = b - a
            if (f < 1e-15) break
            b = 1 / f
        }
        if (k1 <= 1 || abs(ax - h1.toDouble() / k1) > 1e-10 * ax.coerceAtLeast(1.0)) return null
        val g = BigInteger.valueOf(h1).gcd(BigInteger.valueOf(k1)).toLong()
        val num = h1 / g; val den = k1 / g
        if (mixed && num > den) {
            return "$sign${num / den} ${num % den}/$den"
        }
        return "$sign$num/$den"
    }

    /** Converts "1 2/3" or "3/4" style input back? Not needed: the parser reads 3/4 as division. */
    fun plain(v: BigDecimal): String = v.round(MathContext(15)).stripTrailingZeros().toPlainString()

    fun d(x: Double, digits: Int = 10): String {
        if (x.isNaN()) return "—"
        if (x.isInfinite()) return if (x > 0) "∞" else "-∞"
        return format(BigDecimal(x).round(MathContext(digits)), -1)
    }
}
