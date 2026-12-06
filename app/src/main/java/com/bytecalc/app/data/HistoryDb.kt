package com.bytecalc.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class HistoryItem(
    val id: Long,
    val expr: String,
    val result: String,
    val mode: String,
    val time: Long,
    val pinned: Boolean,
    val note: String
)

data class NoteSheet(val id: Long, val title: String, val body: String, val updated: Long)

/** Plain SQLite (no Room) to keep the app small. Stores text only. */
class HistoryDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "bytecalc.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, expr TEXT NOT NULL, result TEXT NOT NULL, " +
                "mode TEXT NOT NULL, time INTEGER NOT NULL, pinned INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL("CREATE INDEX idx_history_time ON history(time)")
        db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, updated INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ------------------------------------------------ history
    fun add(expr: String, result: String, mode: String): Long {
        val id = writableDatabase.insert("history", null, ContentValues().apply {
            put("expr", expr); put("result", result); put("mode", mode); put("time", System.currentTimeMillis())
        })
        trim()
        return id
    }

    /** Re-inserts a deleted item (for Undo). */
    fun restore(item: HistoryItem) {
        writableDatabase.insert("history", null, ContentValues().apply {
            put("id", item.id); put("expr", item.expr); put("result", item.result); put("mode", item.mode)
            put("time", item.time); put("pinned", if (item.pinned) 1 else 0); put("note", item.note)
        })
    }

    fun list(query: String = "", mode: String? = null): List<HistoryItem> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (query.isNotBlank()) { where += "(expr LIKE ? OR result LIKE ? OR note LIKE ?)"; repeat(3) { args += "%$query%" } }
        if (mode != null) { where += "mode = ?"; args += mode }
        val sql = "SELECT id, expr, result, mode, time, pinned, note FROM history" +
            (if (where.isEmpty()) "" else " WHERE " + where.joinToString(" AND ")) +
            " ORDER BY pinned DESC, time DESC LIMIT 1000"
        val out = ArrayList<HistoryItem>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out += HistoryItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getInt(5) == 1, c.getString(6))
        }
        return out
    }

    fun modes(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT DISTINCT mode FROM history ORDER BY mode", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun delete(id: Long) { writableDatabase.delete("history", "id = ?", arrayOf(id.toString())) }

    fun setPinned(id: Long, pinned: Boolean) {
        writableDatabase.update("history", ContentValues().apply { put("pinned", if (pinned) 1 else 0) }, "id = ?", arrayOf(id.toString()))
    }

    fun setNote(id: Long, note: String) {
        writableDatabase.update("history", ContentValues().apply { put("note", note) }, "id = ?", arrayOf(id.toString()))
    }

    /** Clears unpinned history (pinned items are always kept). */
    fun clear() { writableDatabase.delete("history", "pinned = 0", null) }

    fun clearOlderThan(days: Int) {
        if (days <= 0) return
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        writableDatabase.delete("history", "pinned = 0 AND time < ?", arrayOf(cutoff.toString()))
    }

    /** Keeps history at most 5000 entries. */
    private fun trim() {
        writableDatabase.execSQL(
            "DELETE FROM history WHERE pinned = 0 AND id NOT IN (SELECT id FROM history ORDER BY time DESC LIMIT 5000)"
        )
    }

    // ------------------------------------------------ notepad sheets
    fun notes(): List<NoteSheet> {
        val out = ArrayList<NoteSheet>()
        readableDatabase.rawQuery("SELECT id, title, body, updated FROM notes ORDER BY updated DESC", null).use { c ->
            while (c.moveToNext()) out += NoteSheet(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))
        }
        return out
    }

    fun saveNote(id: Long?, title: String, body: String): Long {
        val cv = ContentValues().apply { put("title", title); put("body", body); put("updated", System.currentTimeMillis()) }
        return if (id == null) writableDatabase.insert("notes", null, cv)
        else { writableDatabase.update("notes", cv, "id = ?", arrayOf(id.toString())); id }
    }

    fun deleteNote(id: Long) { writableDatabase.delete("notes", "id = ?", arrayOf(id.toString())) }

    companion object {
        @Volatile private var inst: HistoryDb? = null
        fun get(ctx: Context): HistoryDb = inst ?: synchronized(this) { inst ?: HistoryDb(ctx.applicationContext).also { inst = it } }
    }
}
