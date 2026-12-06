package com.bytecalc.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.bytecalc.app.R
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt

/** Home-screen keypad widget. State is kept in SharedPreferences between taps. */
class CalcWidget : AppWidgetProvider() {

    private val keys = linkedMapOf(
        R.id.k_clear to "C", R.id.k_back to "⌫", R.id.k_pct to "%", R.id.k_div to "÷",
        R.id.k_7 to "7", R.id.k_8 to "8", R.id.k_9 to "9", R.id.k_mul to "×",
        R.id.k_4 to "4", R.id.k_5 to "5", R.id.k_6 to "6", R.id.k_sub to "−",
        R.id.k_1 to "1", R.id.k_2 to "2", R.id.k_3 to "3", R.id.k_add to "+",
        R.id.k_0 to "0", R.id.k_dot to ".", R.id.k_paren to "( )", R.id.k_eq to "="
    )

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_KEY) return
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val store = Store.get(context)
        var expr = store.prefs.getString(PREF_EXPR, "") ?: ""
        var done = store.prefs.getBoolean(PREF_DONE, false)
        val ops = "+−×÷"
        when (key) {
            "C" -> { expr = ""; done = false }
            "⌫" -> { expr = if (done) "" else expr.dropLast(1); done = false }
            "( )" -> {
                val open = expr.count { it == '(' } - expr.count { it == ')' }
                val last = expr.lastOrNull()
                expr += if (open <= 0 || last == null || last in ops || last == '(') "(" else ")"
                done = false
            }
            "=" -> {
                val v = Engine.tryEval(expr)
                if (v != null && expr.isNotBlank()) {
                    HistoryDb.get(context).add(expr, Fmt.plain(v), "Widget")
                    expr = Fmt.plain(v); done = true
                }
            }
            else -> {
                if (done && key !in ops && key != "%") expr = ""
                done = false
                if (key in ops && expr.isNotEmpty() && expr.last() in ops) expr = expr.dropLast(1)
                expr += key
            }
        }
        store.prefs.edit().putString(PREF_EXPR, expr).putBoolean(PREF_DONE, done).apply()
        val mgr = AppWidgetManager.getInstance(context)
        mgr.getAppWidgetIds(ComponentName(context, CalcWidget::class.java)).forEach { mgr.updateAppWidget(it, build(context)) }
    }

    private fun build(ctx: Context): RemoteViews {
        val store = Store.get(ctx)
        val expr = store.prefs.getString(PREF_EXPR, "") ?: ""
        val done = store.prefs.getBoolean(PREF_DONE, false)
        val v = RemoteViews(ctx.packageName, R.layout.widget_calc)
        val value = Engine.tryEval(expr)
        v.setTextViewText(R.id.w_expr, if (done) "" else expr)
        v.setTextViewText(R.id.w_result, when {
            expr.isEmpty() -> "0"
            value != null -> Fmt.format(value)
            else -> expr
        })
        v.setTextColor(R.id.w_result, if (done) 0xFFFFD60A.toInt() else 0xFFFFFFFF.toInt())
        keys.entries.forEachIndexed { i, (id, key) ->
            val intent = Intent(ctx, CalcWidget::class.java).setAction(ACTION_KEY).putExtra(EXTRA_KEY, key)
            v.setOnClickPendingIntent(id, PendingIntent.getBroadcast(ctx, 100 + i, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        return v
    }

    companion object {
        const val ACTION_KEY = "com.bytecalc.app.WIDGET_KEY"
        const val EXTRA_KEY = "key"
        private const val PREF_EXPR = "widget_expr"
        private const val PREF_DONE = "widget_done"
    }
}
