package com.bytecalc.app.data

import android.content.Context
import android.content.SharedPreferences
import com.bytecalc.app.engine.AngleMode
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.engine.Grouping
import java.math.BigDecimal

/** App settings + saved variables/functions, backed by SharedPreferences. */
class Store private constructor(ctx: Context) {
    val prefs: SharedPreferences = ctx.getSharedPreferences("bytecalc", Context.MODE_PRIVATE)

    var decimals: Int
        get() = prefs.getInt("decimals", -1)
        set(v) { prefs.edit().putInt("decimals", v).apply(); Fmt.decimals = v }

    var grouping: Grouping
        get() = runCatching { Grouping.valueOf(prefs.getString("grouping", "INTERNATIONAL")!!) }.getOrDefault(Grouping.INTERNATIONAL)
        set(v) { prefs.edit().putString("grouping", v.name).apply(); Fmt.grouping = v }

    var engineering: Boolean
        get() = prefs.getBoolean("eng", false)
        set(v) { prefs.edit().putBoolean("eng", v).apply(); Fmt.engineering = v }

    var angle: AngleMode
        get() = runCatching { AngleMode.valueOf(prefs.getString("angle", "DEG")!!) }.getOrDefault(AngleMode.DEG)
        set(v) { prefs.edit().putString("angle", v.name).apply(); Engine.angle = v }

    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(v) = prefs.edit().putBoolean("haptics", v).apply()

    var highRefresh: Boolean
        get() = prefs.getBoolean("hz", true)
        set(v) = prefs.edit().putBoolean("hz", v).apply()

    /** 0 = never, otherwise days */
    var autoClearDays: Int
        get() = prefs.getInt("autoclear", 0)
        set(v) = prefs.edit().putInt("autoclear", v).apply()

    var fractionMode: Boolean
        get() = prefs.getBoolean("fraction", false)
        set(v) = prefs.edit().putBoolean("fraction", v).apply()

    var rpnMode: Boolean
        get() = prefs.getBoolean("rpn", false)
        set(v) = prefs.edit().putBoolean("rpn", v).apply()

    var practiceBest: Int
        get() = prefs.getInt("practice_best", 0)
        set(v) = prefs.edit().putInt("practice_best", v).apply()

    /** Order of the scientific function keys (rearrangeable in Settings). */
    var sciKeys: List<String>
        get() {
            val saved = prefs.getString("sci_keys", null)?.split('|')?.filter { it in DEFAULT_SCI_KEYS } ?: emptyList()
            return saved + DEFAULT_SCI_KEYS.filter { it !in saved }
        }
        set(v) = prefs.edit().putString("sci_keys", v.joinToString("|")).apply()

    var currencyJson: String?
        get() = prefs.getString("fx_json", null)
        set(v) = prefs.edit().putString("fx_json", v).apply()

    /** Lite edition: "BDT=122.5;EUR=0.92" — units per 1 USD, typed in by the user. */
    var manualRates: String
        get() = prefs.getString("fx_manual", "") ?: ""
        set(v) = prefs.edit().putString("fx_manual", v).apply()

    var manualRatesTime: Long
        get() = prefs.getLong("fx_manual_time", 0)
        set(v) = prefs.edit().putLong("fx_manual_time", v).apply()

    var currencyTime: Long
        get() = prefs.getLong("fx_time", 0)
        set(v) = prefs.edit().putLong("fx_time", v).apply()

    // ------------------------------------------------ variables & custom functions
    fun saveVariables() {
        prefs.edit()
            .putString("vars", Engine.vars.entries.joinToString("\n") { "${it.key}=${it.value.toPlainString()}" })
            .putString("funcs", Engine.userFuncs.values.joinToString("\n") { it.source })
            .apply()
    }

    private fun loadVariables() {
        prefs.getString("vars", null)?.lines()?.forEach { l ->
            val k = l.substringBefore('=', ""); val v = l.substringAfter('=', "")
            if (k.isNotEmpty()) runCatching { Engine.vars[k] = BigDecimal(v) }
        }
        prefs.getString("funcs", null)?.lines()?.filter { it.isNotBlank() }?.forEach { src ->
            runCatching { Engine.execute(src, setAns = false) }
        }
    }

    fun deleteFunction(name: String) { Engine.userFuncs.remove(name); saveVariables() }
    fun deleteVariable(name: String) { if (name != "ans") Engine.vars.remove(name); saveVariables() }

    init {
        Fmt.decimals = decimals
        Fmt.grouping = grouping
        Fmt.engineering = engineering
        Engine.angle = angle
        loadVariables()
    }

    companion object {
        val DEFAULT_SCI_KEYS = listOf(
            "sin", "cos", "tan", "ln", "log", "√", "x²", "xʸ", "x!", "π", "e", "(", ")",
            "sin⁻¹", "cos⁻¹", "tan⁻¹", "sinh", "cosh", "tanh", "∛", "10ˣ", "eˣ", "1/x", "|x|",
            "nCr", "nPr", ",", "mod", "EXP", "Ans", "rand", "gcd", "lcm"
        )

        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}
