package com.habitat.companion.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.habitat.companion.ledger.LedgerEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-source-of-truth SQLiteOpenHelper database — zero Room, zero KSP.
 * - DB v2 adds `schema_version` and `origin` columns non-destructively.
 * - Exposes a live `StateFlow<List<LedgerEvent>>` ordered strictly `timestamp_ms DESC, row_id DESC`.
 * - Preserves unknown future event `type` strings verbatim without dropping or crashing.
 */
class LedgerDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    private val _eventsDescFlow = MutableStateFlow<List<LedgerEvent>>(emptyList())
    val eventsDescFlow: StateFlow<List<LedgerEvent>> = _eventsDescFlow.asStateFlow()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        setWriteAheadLoggingEnabled(true)
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) {
            if (db.isWriteAheadLoggingEnabled) {
                runCatching { db.rawQuery("PRAGMA synchronous = NORMAL", null).use { it.moveToFirst() } }
            }
            ensurePerfIndexes(db)
        }
    }

    private fun ensurePerfIndexes(db: SQLiteDatabase) {
        runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_events_type ON $TABLE_EVENTS (type)") }
        runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_events_device_ts ON $TABLE_EVENTS (device_id, timestamp_ms)") }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_EVENTS (
                row_id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_id TEXT NOT NULL UNIQUE,
                device_id TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                schema_version INTEGER NOT NULL DEFAULT 1,
                origin TEXT NOT NULL DEFAULT 'USER',
                type TEXT NOT NULL,
                gold_delta INTEGER NOT NULL,
                xp_delta INTEGER NOT NULL,
                hp_delta INTEGER NOT NULL,
                debt_minutes_delta INTEGER NOT NULL,
                meta_json TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_ledger_events_ts_desc ON $TABLE_EVENTS (timestamp_ms DESC, row_id DESC)"
        )
        ensurePerfIndexes(db)
        db.execSQL(
            """
            CREATE TABLE $TABLE_PLUGIN_CONFIGS (
                plugin_id TEXT PRIMARY KEY,
                config_json TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_EVENTS ADD COLUMN schema_version INTEGER NOT NULL DEFAULT 1")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_EVENTS ADD COLUMN origin TEXT NOT NULL DEFAULT 'USER'")
            }
            runCatching {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_events_ts_desc ON $TABLE_EVENTS (timestamp_ms DESC, row_id DESC)")
            }
        }
        ensurePerfIndexes(db)
    }

    @Synchronized
    fun refreshSnapshot(): List<LedgerEvent> {
        val desc = queryEvents("timestamp_ms DESC, row_id DESC")
        _eventsDescFlow.value = desc
        return desc
    }

    @Synchronized
    fun getAllEventsAsc(): List<LedgerEvent> = queryEvents("timestamp_ms ASC, row_id ASC")

    @Synchronized
    fun getAllEventsDesc(): List<LedgerEvent> = refreshSnapshot()

    private fun queryEvents(orderBy: String): List<LedgerEvent> {
        val result = mutableListOf<LedgerEvent>()
        readableDatabase.query(
            TABLE_EVENTS,
            EVENTS_PROJECTION,
            null,
            null,
            null,
            null,
            orderBy
        ).use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow("event_id")
            val idxDevice = cursor.getColumnIndexOrThrow("device_id")
            val idxTs = cursor.getColumnIndexOrThrow("timestamp_ms")
            val idxSchema = cursor.getColumnIndex("schema_version")
            val idxOrigin = cursor.getColumnIndex("origin")
            val idxType = cursor.getColumnIndexOrThrow("type")
            val idxGold = cursor.getColumnIndexOrThrow("gold_delta")
            val idxXp = cursor.getColumnIndexOrThrow("xp_delta")
            val idxHp = cursor.getColumnIndexOrThrow("hp_delta")
            val idxDebt = cursor.getColumnIndexOrThrow("debt_minutes_delta")
            val idxMeta = cursor.getColumnIndexOrThrow("meta_json")

            while (cursor.moveToNext()) {
                val rawType = cursor.getString(idxType) // Preserve unknown future event types verbatim
                result.add(
                    LedgerEvent(
                        id = cursor.getString(idxId),
                        deviceId = cursor.getString(idxDevice),
                        timestampMs = cursor.getLong(idxTs),
                        schemaVersion = if (idxSchema >= 0) cursor.getInt(idxSchema) else 1,
                        origin = if (idxOrigin >= 0) cursor.getString(idxOrigin) else LedgerEvent.ORIGIN_USER,
                        typeName = rawType,
                        goldDelta = cursor.getInt(idxGold),
                        xpDelta = cursor.getInt(idxXp),
                        hpDelta = cursor.getInt(idxHp),
                        debtMinutesDelta = cursor.getInt(idxDebt),
                        metaJson = cursor.getString(idxMeta)
                    )
                )
            }
        }
        return result
    }

    @Synchronized
    fun insert(event: LedgerEvent): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("event_id", event.id)
            put("device_id", event.deviceId)
            put("timestamp_ms", event.timestampMs)
            put("schema_version", event.schemaVersion)
            put("origin", event.origin)
            put("type", event.typeName)
            put("gold_delta", event.goldDelta)
            put("xp_delta", event.xpDelta)
            put("hp_delta", event.hpDelta)
            put("debt_minutes_delta", event.debtMinutesDelta)
            put("meta_json", event.metaJson)
        }
        var rowId = -1L
        db.beginTransaction()
        try {
            rowId = db.insertWithOnConflict(
                TABLE_EVENTS,
                null,
                values,
                SQLiteDatabase.CONFLICT_IGNORE
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (rowId != -1L) {
            refreshSnapshot()
        }
        return rowId
    }

    /**
     * Atomically inserts [events] in a single transaction, skipping any event whose `event_id`
     * already exists in SQLite (`CONFLICT_IGNORE`). Returns `(insertedCount, duplicateCount)`.
     */
    @Synchronized
    fun insertBatchIdempotent(events: List<LedgerEvent>): Pair<Int, Int> {
        if (events.isEmpty()) return 0 to 0
        val db = writableDatabase
        var inserted = 0
        var duplicates = 0
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(INSERT_EVENT_IGNORE_SQL)
            try {
                for (event in events) {
                    stmt.clearBindings()
                    stmt.bindString(1, event.id)
                    stmt.bindString(2, event.deviceId)
                    stmt.bindLong(3, event.timestampMs)
                    stmt.bindLong(4, event.schemaVersion.toLong())
                    stmt.bindString(5, event.origin)
                    stmt.bindString(6, event.typeName)
                    stmt.bindLong(7, event.goldDelta.toLong())
                    stmt.bindLong(8, event.xpDelta.toLong())
                    stmt.bindLong(9, event.hpDelta.toLong())
                    stmt.bindLong(10, event.debtMinutesDelta.toLong())
                    stmt.bindString(11, event.metaJson)
                    val rowId = stmt.executeInsert()
                    if (rowId != -1L) {
                        inserted++
                    } else {
                        duplicates++
                    }
                }
            } finally {
                stmt.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (inserted > 0) {
            refreshSnapshot()
        }
        return inserted to duplicates
    }

    @Synchronized
    fun countSandboxEvents(): Int {
        readableDatabase.query(
            TABLE_EVENTS,
            arrayOf("COUNT(*)"),
            "origin = ?",
            arrayOf(LedgerEvent.ORIGIN_SANDBOX),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    /**
     * Idempotent startup migration: removes ONLY legacy DB v1 zero-delta noise rows
     * (`DEBT_PAID_DOWN {"minutes":0}` with zero gold/xp/hp/debt deltas). Non-zero user
     * history is never touched. Returns the number of deleted noise rows.
     */
    @Synchronized
    fun deleteLegacyZeroDeltaNoise(): Int {
        val db = writableDatabase
        val noiseIds = mutableListOf<String>()
        readableDatabase.query(
            TABLE_EVENTS,
            arrayOf("event_id", "type", "meta_json", "gold_delta", "xp_delta", "hp_delta", "debt_minutes_delta"),
            "type = ?",
            arrayOf("DEBT_PAID_DOWN"),
            null,
            null,
            null
        ).use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow("event_id")
            val idxMeta = cursor.getColumnIndexOrThrow("meta_json")
            while (cursor.moveToNext()) {
                val meta = cursor.getString(idxMeta) ?: continue
                val isZeroMinutes = meta.contains("\"minutes\":0") || meta.contains("\"minutes\": 0")
                val allDeltasZero = cursor.getInt(3) == 0 && cursor.getInt(4) == 0 &&
                    cursor.getInt(5) == 0 && cursor.getInt(6) == 0
                if (isZeroMinutes && allDeltasZero) noiseIds.add(cursor.getString(idxId))
            }
        }
        if (noiseIds.isEmpty()) return 0
        var deleted = 0
        db.beginTransaction()
        try {
            for (id in noiseIds) {
                deleted += db.delete(TABLE_EVENTS, "event_id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (deleted > 0) refreshSnapshot()
        return deleted
    }

    @Synchronized
    fun deleteSandboxEvents(): Int {
        val db = writableDatabase
        var deleted = 0
        db.beginTransaction()
        try {
            deleted = db.delete(
                TABLE_EVENTS,
                "origin = ? AND meta_json NOT LIKE ? AND meta_json NOT LIKE ?",
                arrayOf(
                    LedgerEvent.ORIGIN_SANDBOX,
                    "%\"action\":\"break_glass\"%",
                    "%\"action\": \"break_glass\"%"
                )
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshSnapshot()
        return deleted
    }

    @Synchronized
    fun clearAllEvents() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_EVENTS, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _eventsDescFlow.value = emptyList()
    }

    @Synchronized
    fun getPluginConfig(pluginId: String): String {
        readableDatabase.query(
            TABLE_PLUGIN_CONFIGS,
            arrayOf("config_json"),
            "plugin_id = ?",
            arrayOf(pluginId),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else "{}"
        }
    }

    @Synchronized
    fun setPluginConfig(pluginId: String, configJson: String) {
        val values = ContentValues().apply {
            put("plugin_id", pluginId)
            put("config_json", configJson)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_PLUGIN_CONFIGS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    companion object {
        private const val DB_NAME = "habitat_companion_ledger.db"
        private const val DB_VERSION = 2
        private const val TABLE_EVENTS = "ledger_events"
        private const val TABLE_PLUGIN_CONFIGS = "plugin_configs"

        private val EVENTS_PROJECTION = arrayOf(
            "event_id",
            "device_id",
            "timestamp_ms",
            "schema_version",
            "origin",
            "type",
            "gold_delta",
            "xp_delta",
            "hp_delta",
            "debt_minutes_delta",
            "meta_json",
        )

        private const val INSERT_EVENT_IGNORE_SQL =
            "INSERT OR IGNORE INTO $TABLE_EVENTS " +
                "(event_id, device_id, timestamp_ms, schema_version, origin, type, gold_delta, xp_delta, hp_delta, debt_minutes_delta, meta_json) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"

        @Volatile
        private var instance: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase =
            instance ?: synchronized(this) {
                instance ?: LedgerDatabase(context.applicationContext).also { instance = it }
            }
    }
}
