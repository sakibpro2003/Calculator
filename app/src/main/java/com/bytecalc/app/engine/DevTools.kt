package com.bytecalc.app.engine

import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.CRC32
import kotlin.math.roundToInt

object DevTools {

    // ------------------------------------------------ Subnet / IP
    private fun ipToLong(ip: String): Long {
        val p = ip.trim().split('.')
        if (p.size != 4) throw CalcException("IP must look like 192.168.1.10")
        return p.fold(0L) { acc, s ->
            val v = s.toIntOrNull() ?: throw CalcException("Bad IP part '$s'")
            if (v !in 0..255) throw CalcException("IP parts must be 0–255")
            (acc shl 8) or v.toLong()
        }
    }

    private fun longToIp(v: Long) = (3 downTo 0).joinToString(".") { ((v shr (it * 8)) and 255).toString() }

    /** Input: "192.168.1.10/24" or "192.168.1.10 255.255.255.0" */
    fun subnet(input: String): List<Pair<String, String>> {
        val s = input.trim()
        val (ipS, prefix) = when {
            '/' in s -> s.substringBefore('/') to (s.substringAfter('/').trim().toIntOrNull() ?: throw CalcException("Bad prefix"))
            ' ' in s -> {
                val mask = ipToLong(s.substringAfter(' '))
                val pre = java.lang.Long.bitCount(mask)
                if (mask != ((0xFFFFFFFFL shl (32 - pre)) and 0xFFFFFFFFL)) throw CalcException("Invalid subnet mask")
                s.substringBefore(' ') to pre
            }
            else -> s to 24
        }
        if (prefix !in 0..32) throw CalcException("Prefix must be 0–32")
        val ip = ipToLong(ipS)
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val net = ip and mask
        val bcast = net or (mask.inv() and 0xFFFFFFFFL)
        val total = 1L shl (32 - prefix)
        val hosts = when (prefix) { 32 -> 1L; 31 -> 2L; else -> total - 2 }
        val first = if (prefix >= 31) net else net + 1
        val last = if (prefix >= 31) bcast else bcast - 1
        val cls = when ((ip shr 24).toInt()) { in 0..127 -> "A"; in 128..191 -> "B"; in 192..223 -> "C"; in 224..239 -> "D (multicast)"; else -> "E" }
        val private = (ip shr 24) == 10L || (ip shr 20) == 0xAC1L || (ip shr 16) == 0xC0A8L
        return listOf(
            "Address" to "${longToIp(ip)}/$prefix",
            "Netmask" to longToIp(mask),
            "Wildcard" to longToIp(mask.inv() and 0xFFFFFFFFL),
            "Network" to longToIp(net),
            "Broadcast" to longToIp(bcast),
            "First host" to longToIp(first),
            "Last host" to longToIp(last),
            "Usable hosts" to Fmt.group(hosts.toString(), Grouping.INTERNATIONAL),
            "Total addresses" to Fmt.group(total.toString(), Grouping.INTERNATIONAL),
            "Class" to cls,
            "Private range" to if (private) "Yes" else "No",
            "Binary mask" to java.lang.Long.toBinaryString(mask).padStart(32, '0').chunked(8).joinToString(".")
        )
    }

    // ------------------------------------------------ Unix time
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun fromUnix(input: String): List<Pair<String, String>> {
        val n = input.trim().toLongOrNull() ?: throw CalcException("Enter a whole number")
        val ms = if (kotlin.math.abs(n) > 99_999_999_999L) n else n * 1000 // auto-detect seconds vs milliseconds
        val inst = Instant.ofEpochMilli(ms)
        return listOf(
            "Local time" to LocalDateTime.ofInstant(inst, ZoneId.systemDefault()).format(fmt),
            "UTC" to LocalDateTime.ofInstant(inst, ZoneOffset.UTC).format(fmt),
            "ISO 8601" to inst.toString(),
            "Read as" to if (ms == n) "milliseconds" else "seconds"
        )
    }

    /** "2026-12-05 20:30:00" (local time) → seconds */
    fun toUnix(input: String): List<Pair<String, String>> {
        val t = input.trim().let { if (it.length == 10) "$it 00:00:00" else if (it.length == 16) "$it:00" else it }
        val dt = try { LocalDateTime.parse(t, fmt) } catch (_: Exception) { throw CalcException("Use yyyy-MM-dd HH:mm:ss") }
        val sec = dt.atZone(ZoneId.systemDefault()).toEpochSecond()
        return listOf("Seconds" to sec.toString(), "Milliseconds" to (sec * 1000).toString())
    }

    fun now(): String = (System.currentTimeMillis() / 1000).toString()

    // ------------------------------------------------ Colour
    data class Rgb(val r: Int, val g: Int, val b: Int)

    fun parseColor(input: String): Rgb {
        val s = input.trim().removePrefix("#")
        Regex("^[0-9a-fA-F]{6}$").matchEntire(s)?.let { return Rgb(s.substring(0, 2).toInt(16), s.substring(2, 4).toInt(16), s.substring(4, 6).toInt(16)) }
        Regex("^[0-9a-fA-F]{3}$").matchEntire(s)?.let { return Rgb(s[0].digitToInt(16) * 17, s[1].digitToInt(16) * 17, s[2].digitToInt(16) * 17) }
        val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(s).map { it.value.toDouble() }.toList()
        if (nums.size == 3) {
            if (s.lowercase().startsWith("hsl")) return hslToRgb(nums[0], nums[1] / 100, nums[2] / 100)
            if (nums.any { it !in 0.0..255.0 }) throw CalcException("RGB values must be 0–255")
            return Rgb(nums[0].roundToInt(), nums[1].roundToInt(), nums[2].roundToInt())
        }
        throw CalcException("Try #FFD60A, 255 214 10 or hsl(50, 100, 52)")
    }

    fun hslToRgb(h: Double, s: Double, l: Double): Rgb {
        val c = (1 - kotlin.math.abs(2 * l - 1)) * s
        val hp = ((h % 360) + 360) % 360 / 60
        val x = c * (1 - kotlin.math.abs(hp % 2 - 1))
        val (r1, g1, b1) = when (hp.toInt()) { 0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x); 3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x) }
        val m = l - c / 2
        return Rgb(((r1 + m) * 255).roundToInt(), ((g1 + m) * 255).roundToInt(), ((b1 + m) * 255).roundToInt())
    }

    fun colorInfo(c: Rgb): List<Pair<String, String>> {
        val r = c.r / 255.0; val g = c.g / 255.0; val b = c.b / 255.0
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
        val l = (mx + mn) / 2
        val s = if (d == 0.0) 0.0 else d / (1 - kotlin.math.abs(2 * l - 1))
        var h = when { d == 0.0 -> 0.0; mx == r -> 60 * (((g - b) / d) % 6); mx == g -> 60 * ((b - r) / d + 2); else -> 60 * ((r - g) / d + 4) }
        if (h < 0) h += 360
        val v = mx; val sv = if (mx == 0.0) 0.0 else d / mx
        val k = 1 - mx
        val cmyk = if (k == 1.0) "0, 0, 0, 100" else listOf((1 - r - k) / (1 - k), (1 - g - k) / (1 - k), (1 - b - k) / (1 - k), k).joinToString(", ") { (it * 100).roundToInt().toString() }
        return listOf(
            "HEX" to "#%02X%02X%02X".format(c.r, c.g, c.b),
            "RGB" to "${c.r}, ${c.g}, ${c.b}",
            "HSL" to "${h.roundToInt()}°, ${(s * 100).roundToInt()}%, ${(l * 100).roundToInt()}%",
            "HSV" to "${h.roundToInt()}°, ${(sv * 100).roundToInt()}%, ${(v * 100).roundToInt()}%",
            "CMYK %" to cmyk,
            "Android ARGB" to "0xFF%02X%02X%02X".format(c.r, c.g, c.b)
        )
    }

    // ------------------------------------------------ Download time
    fun downloadTime(sizeBytes: Double, bitsPerSecond: Double): String {
        if (sizeBytes <= 0 || bitsPerSecond <= 0) throw CalcException("Enter size and speed")
        var sec = sizeBytes * 8 / bitsPerSecond
        val d = (sec / 86400).toLong(); sec -= d * 86400
        val h = (sec / 3600).toLong(); sec -= h * 3600
        val m = (sec / 60).toLong(); sec -= m * 60
        return buildString {
            if (d > 0) append("${d}d ")
            if (h > 0 || d > 0) append("${h}h ")
            if (m > 0 || h > 0 || d > 0) append("${m}m ")
            append(Fmt.d(sec, 3)).append("s")
        }
    }

    // ------------------------------------------------ Text encodings
    fun textToCodes(text: String): List<Pair<String, String>> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return listOf(
            "Hex (UTF-8)" to bytes.joinToString(" ") { "%02X".format(it) },
            "Binary" to bytes.joinToString(" ") { Integer.toBinaryString(it.toInt() and 255).padStart(8, '0') },
            "Decimal" to bytes.joinToString(" ") { (it.toInt() and 255).toString() },
            "Unicode" to text.codePoints().toArray().joinToString(" ") { "U+%04X".format(it) },
            "Base64" to android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        )
    }

    /** Hex ("48 65 6C"), binary ("01001000 ...") or decimal bytes → text */
    fun codesToText(codes: String): String {
        val parts = codes.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ""
        val radix = when {
            parts.all { it.length == 8 && it.all { c -> c == '0' || c == '1' } } -> 2
            parts.all { p -> p.removePrefix("0x").all { it.isDigit() } && p.length <= 3 } -> 10
            else -> 16
        }
        val bytes = parts.map { (it.removePrefix("0x").toIntOrNull(radix) ?: throw CalcException("Bad code '$it'")).toByte() }.toByteArray()
        return String(bytes, Charsets.UTF_8)
    }

    // ------------------------------------------------ Hashes
    fun hashes(text: String): List<Pair<String, String>> {
        val b = text.toByteArray(Charsets.UTF_8)
        fun h(alg: String) = MessageDigest.getInstance(alg).digest(b).joinToString("") { "%02x".format(it) }
        val crc = CRC32().apply { update(b) }.value
        return listOf("CRC32" to "%08x".format(crc), "MD5" to h("MD5"), "SHA-1" to h("SHA-1"), "SHA-256" to h("SHA-256"), "SHA-512" to h("SHA-512"))
    }

    // ------------------------------------------------ IEEE 754
    fun ieeeFromDecimal(input: String): List<Pair<String, String>> {
        val d = input.trim().toDoubleOrNull() ?: Engine.eval(input).toDouble()
        val f = d.toFloat()
        val fb = java.lang.Float.floatToIntBits(f)
        val db = java.lang.Double.doubleToLongBits(d)
        val fbin = Integer.toBinaryString(fb).padStart(32, '0')
        val dbin = java.lang.Long.toBinaryString(db).padStart(64, '0')
        return listOf(
            "Float32 hex" to "%08X".format(fb),
            "Float32 bits" to "${fbin[0]} | ${fbin.substring(1, 9)} | ${fbin.substring(9)}",
            "Float32 stored value" to f.toString(),
            "Float64 hex" to "%016X".format(db),
            "Float64 bits" to "${dbin[0]} | ${dbin.substring(1, 12)} | ${dbin.substring(12)}",
            "Float64 exponent" to (((db shr 52) and 0x7FF) - 1023).toString()
        )
    }

    fun ieeeFromHex(input: String): List<Pair<String, String>> {
        val h = input.trim().removePrefix("0x").removePrefix("0X").replace(" ", "")
        return when (h.length) {
            8 -> listOf("Float32 value" to java.lang.Float.intBitsToFloat(java.lang.Long.parseLong(h, 16).toInt()).toString())
            16 -> listOf("Float64 value" to java.lang.Double.longBitsToDouble(java.lang.Long.parseUnsignedLong(h, 16)).toString())
            else -> throw CalcException("Enter 8 hex digits (float) or 16 (double)")
        }
    }
}
