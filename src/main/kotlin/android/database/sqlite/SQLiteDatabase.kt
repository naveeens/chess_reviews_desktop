package android.database.sqlite

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Android's SQLiteDatabase over one sqlite-jdbc connection; a lock lets one thread at a time use it, a transaction included. */
class SQLiteDatabase internal constructor(private val conn: Connection) {
    private val lock = ReentrantLock()
    private var depth = 0
    private var failed = false
    private val ok = ArrayDeque<Boolean>()

    private fun bind(st: PreparedStatement, args: Array<out Any?>?) {
        args?.forEachIndexed { i, a ->
            when (a) {
                null -> st.setNull(i + 1, java.sql.Types.NULL)
                is String -> st.setString(i + 1, a)
                is Int -> st.setInt(i + 1, a)
                is Long -> st.setLong(i + 1, a)
                is Double -> st.setDouble(i + 1, a)
                is Float -> st.setDouble(i + 1, a.toDouble())
                is ByteArray -> st.setBytes(i + 1, a)
                is Boolean -> st.setInt(i + 1, if (a) 1 else 0)
                else -> st.setString(i + 1, a.toString())
            }
        }
    }

    fun execSQL(sql: String) = lock.withLock { conn.createStatement().use { it.execute(sql) }; Unit }
    fun execSQL(sql: String, args: Array<out Any?>) = lock.withLock { conn.prepareStatement(sql).use { bind(it, args); it.execute() }; Unit }

    fun rawQuery(sql: String, args: Array<out String?>?): Cursor = lock.withLock {
        conn.prepareStatement(sql).use { st ->
            bind(st, args)
            st.executeQuery().use { rs ->
                val md = rs.metaData
                val cols = (1..md.columnCount).map { md.getColumnLabel(it) }
                val rows = ArrayList<Array<Any?>>()
                while (rs.next()) rows += Array(cols.size) { rs.getObject(it + 1) }
                Cursor(cols, rows)
            }
        }
    }

    fun query(
        table: String, columns: Array<String>?, selection: String?, selectionArgs: Array<String>?,
        groupBy: String?, having: String?, orderBy: String?, limit: String? = null,
    ): Cursor {
        val sql = buildString {
            append("SELECT ").append(columns?.joinToString(", ") ?: "*").append(" FROM ").append(table)
            if (!selection.isNullOrBlank()) append(" WHERE ").append(selection)
            if (!groupBy.isNullOrBlank()) append(" GROUP BY ").append(groupBy)
            if (!having.isNullOrBlank()) append(" HAVING ").append(having)
            if (!orderBy.isNullOrBlank()) append(" ORDER BY ").append(orderBy)
            if (!limit.isNullOrBlank()) append(" LIMIT ").append(limit)
        }
        return rawQuery(sql, selectionArgs)
    }

    fun insertWithOnConflict(table: String, nullColumnHack: String?, values: ContentValues, conflict: Int): Long = lock.withLock {
        val verb = when (conflict) { CONFLICT_REPLACE -> "INSERT OR REPLACE"; CONFLICT_IGNORE -> "INSERT OR IGNORE"; else -> "INSERT" }
        val keys = values.map.keys.toList()
        val sql = "$verb INTO $table (${keys.joinToString(", ")}) VALUES (${keys.joinToString(", ") { "?" }})"
        try {
            conn.prepareStatement(sql).use { bind(it, values.map.values.toTypedArray()); if (it.executeUpdate() == 0) return -1 }
            conn.createStatement().use { s -> s.executeQuery("SELECT last_insert_rowid()").use { if (it.next()) it.getLong(1) else -1 } }
        } catch (e: java.sql.SQLException) {
            if (conflict == CONFLICT_NONE) -1 else throw e
        }
    }

    fun insert(table: String, nullColumnHack: String?, values: ContentValues): Long = insertWithOnConflict(table, nullColumnHack, values, CONFLICT_NONE)
    fun replace(table: String, nullColumnHack: String?, values: ContentValues): Long = insertWithOnConflict(table, nullColumnHack, values, CONFLICT_REPLACE)

    fun update(table: String, values: ContentValues, where: String?, whereArgs: Array<String>?): Int = lock.withLock {
        val keys = values.map.keys.toList()
        val sql = "UPDATE $table SET ${keys.joinToString(", ") { "$it = ?" }}" + (if (where.isNullOrBlank()) "" else " WHERE $where")
        conn.prepareStatement(sql).use { bind(it, (values.map.values.toList() + (whereArgs?.toList() ?: emptyList())).toTypedArray()); it.executeUpdate() }
    }

    fun delete(table: String, where: String?, whereArgs: Array<String>?): Int = lock.withLock {
        conn.prepareStatement("DELETE FROM $table" + (if (where.isNullOrBlank()) "" else " WHERE $where")).use { bind(it, whereArgs); it.executeUpdate() }
    }

    fun beginTransaction() {
        lock.lock()
        if (depth++ == 0) { failed = false; conn.autoCommit = false }
        ok.addLast(false)
    }

    fun setTransactionSuccessful() { ok[ok.lastIndex] = true }

    fun endTransaction() {
        try {
            if (!ok.removeLast()) failed = true
            if (--depth == 0) {
                if (failed) conn.rollback() else conn.commit()
                conn.autoCommit = true
            }
        } finally {
            lock.unlock()
        }
    }

    fun setForeignKeyConstraintsEnabled(on: Boolean) = execSQL("PRAGMA foreign_keys = ${if (on) "ON" else "OFF"}")
    fun enableWriteAheadLogging(): Boolean { rawQuery("PRAGMA journal_mode = WAL", null).close(); return true }
    var version: Int
        get() = rawQuery("PRAGMA user_version", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        set(v) = execSQL("PRAGMA user_version = $v")

    fun close() = conn.close()

    companion object {
        const val CONFLICT_NONE = 0
        const val CONFLICT_ROLLBACK = 1
        const val CONFLICT_ABORT = 2
        const val CONFLICT_FAIL = 3
        const val CONFLICT_IGNORE = 4
        const val CONFLICT_REPLACE = 5

        internal fun open(path: String) = SQLiteDatabase(DriverManager.getConnection("jdbc:sqlite:$path"))
        const val OPEN_READWRITE = 0

        /** Android's: opens the database file at [path] on its own connection. */
        fun openDatabase(path: String, factory: Any?, flags: Int) = open(path)
    }
}

/** Android's SQLiteOpenHelper: opens the file once, then creates or upgrades it by PRAGMA user_version. */
abstract class SQLiteOpenHelper(private val context: Context, private val name: String, factory: Any?, private val version: Int) {
    private var db: SQLiteDatabase? = null

    open fun onConfigure(db: SQLiteDatabase) {}
    abstract fun onCreate(db: SQLiteDatabase)
    abstract fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)
    open fun onOpen(db: SQLiteDatabase) {}

    @get:Synchronized
    val writableDatabase: SQLiteDatabase
        get() = db ?: SQLiteDatabase.open(context.getDatabasePath(name).absolutePath).also { d ->
            onConfigure(d)
            val old = d.version
            if (old != version) {
                if (old == 0) onCreate(d) else onUpgrade(d, old, version)
                d.version = version
            }
            onOpen(d)
            db = d
        }
    val readableDatabase: SQLiteDatabase get() = writableDatabase

    @Synchronized
    fun close() { db?.close(); db = null }
}
