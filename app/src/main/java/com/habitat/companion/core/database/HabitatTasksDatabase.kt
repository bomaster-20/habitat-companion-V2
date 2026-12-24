package com.habitat.companion.core.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.TaskFocusPreset
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus

/**
 * Dedicated SQLiteOpenHelper database for unified tasks (local + Google Tasks + pinned Calendar
 * events) and idempotent task-linked photo-proof verification records.
 * Keeps guarded `LedgerDatabase.kt` completely untouched.
 */
class HabitatTasksDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {

    data class ProofRecord(
        val targetId: String,
        val targetKind: String,
        val targetTitle: String,
        val filePath: String,
        val sha256: String,
        val byteSize: Long,
        val verifiedAtMs: Long,
        val rewardClaimed: Boolean,
        val verificationState: ProofVerificationState = ProofVerificationState.LOCAL_HASH_ONLY,
        val challengePrompt: String = "",
        val aiReason: String = "",
        val aiConfidence: Float = 0f,
    )

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        try {
            setWriteAheadLoggingEnabled(true)
        } catch (t: Throwable) {
            HabitatDiag.log("DB", "tasks setWriteAheadLoggingEnabled failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) {
            try {
                if (db.isWriteAheadLoggingEnabled) {
                    db.rawQuery("PRAGMA synchronous = NORMAL", null).use { }
                }
            } catch (t: Throwable) {
                HabitatDiag.log("DB", "tasks PRAGMA synchronous failed: ${t.javaClass.simpleName}: ${t.message}")
            }
            ensureCalendarAndSyncColumns(db)
            ensureIndexes(db)
        }
    }

    private fun ensureCalendarAndSyncColumns(db: SQLiteDatabase) {
        safeAddColumn(db, TABLE_TASKS, "linked_calendar_event_id", "INTEGER")
        safeAddColumn(db, TABLE_TASKS, "linked_calendar_key", "TEXT NOT NULL DEFAULT ''")
        safeAddColumn(db, TABLE_TASKS, "local_time_of_day", "TEXT NOT NULL DEFAULT ''")
        safeAddColumn(db, TABLE_TASKS, "show_on_calendar", "INTEGER NOT NULL DEFAULT 0")
        safeAddColumn(db, TABLE_TASKS, "sync_pending", "INTEGER NOT NULL DEFAULT 0")
        safeAddColumn(db, TABLE_TASKS, "pending_op", "TEXT NOT NULL DEFAULT ''")
    }

    private fun ensureIndexes(db: SQLiteDatabase) {
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tasks_source_ext ON $TABLE_TASKS (source, external_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tasks_source_list ON $TABLE_TASKS (source, list_id)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_tasks_open_order ON $TABLE_TASKS (included_in_habitat DESC, updated_at_ms DESC) WHERE status = 'OPEN'",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_tasks_sync_live ON $TABLE_TASKS (deleted_at_ms, lamport_clock DESC, updated_at_ms DESC)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_outbox_clock ON $TABLE_SYNC_OUTBOX (lamport_clock ASC, outbox_id ASC)",
            )
        } catch (t: Throwable) {
            HabitatDiag.log("DB", "tasks ensureIndexes failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                task_id TEXT PRIMARY KEY,
                source TEXT NOT NULL,
                external_id TEXT NOT NULL DEFAULT '',
                list_id TEXT NOT NULL DEFAULT '',
                list_title TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL,
                notes TEXT NOT NULL DEFAULT '',
                due_label TEXT NOT NULL DEFAULT '',
                due_ms INTEGER,
                duration_minutes INTEGER NOT NULL DEFAULT 25,
                focus_preset TEXT NOT NULL DEFAULT 'MCQ_SPRINT',
                included_in_habitat INTEGER NOT NULL DEFAULT 1,
                status TEXT NOT NULL DEFAULT 'OPEN',
                proof_path TEXT,
                proof_sha256 TEXT,
                proof_verified_at_ms INTEGER,
                reward_claimed INTEGER NOT NULL DEFAULT 0,
                proof_required INTEGER NOT NULL DEFAULT 0,
                proof_verification_state TEXT NOT NULL DEFAULT 'NONE',
                proof_challenge_prompt TEXT NOT NULL DEFAULT '',
                proof_ai_reason TEXT NOT NULL DEFAULT '',
                proof_ai_confidence REAL NOT NULL DEFAULT 0.0,
                assigned_role TEXT NOT NULL DEFAULT '',
                challenge_token TEXT NOT NULL DEFAULT '',
                proof_verdict_json TEXT NOT NULL DEFAULT '',
                updated_at_ms INTEGER NOT NULL,
                lamport_clock INTEGER NOT NULL DEFAULT 0,
                origin_device_id TEXT NOT NULL DEFAULT '',
                deleted_at_ms INTEGER NOT NULL DEFAULT 0,
                linked_calendar_event_id INTEGER,
                linked_calendar_key TEXT NOT NULL DEFAULT '',
                local_time_of_day TEXT NOT NULL DEFAULT '',
                show_on_calendar INTEGER NOT NULL DEFAULT 0,
                sync_pending INTEGER NOT NULL DEFAULT 0,
                pending_op TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_PROOFS (
                target_id TEXT PRIMARY KEY,
                target_kind TEXT NOT NULL,
                target_title TEXT NOT NULL,
                file_path TEXT NOT NULL,
                sha256 TEXT NOT NULL,
                byte_size INTEGER NOT NULL,
                verified_at_ms INTEGER NOT NULL,
                reward_claimed INTEGER NOT NULL DEFAULT 0,
                verification_state TEXT NOT NULL DEFAULT 'LOCAL_HASH_ONLY',
                challenge_prompt TEXT NOT NULL DEFAULT '',
                ai_reason TEXT NOT NULL DEFAULT '',
                ai_confidence REAL NOT NULL DEFAULT 0.0,
                lamport_clock INTEGER NOT NULL DEFAULT 0,
                origin_device_id TEXT NOT NULL DEFAULT '',
                deleted_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        createSyncTables(db)
        ensureIndexes(db)
    }

    private fun createSyncTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SYNC_OUTBOX (
                outbox_id INTEGER PRIMARY KEY AUTOINCREMENT,
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                lamport_clock INTEGER NOT NULL,
                created_at_ms INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SYNC_STATE (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            safeAddColumn(db, TABLE_TASKS, "proof_required", "INTEGER NOT NULL DEFAULT 0")
            safeAddColumn(db, TABLE_TASKS, "proof_verification_state", "TEXT NOT NULL DEFAULT 'NONE'")
            safeAddColumn(db, TABLE_TASKS, "proof_challenge_prompt", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_TASKS, "proof_ai_reason", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_TASKS, "proof_ai_confidence", "REAL NOT NULL DEFAULT 0.0")
            safeAddColumn(db, TABLE_PROOFS, "verification_state", "TEXT NOT NULL DEFAULT 'LOCAL_HASH_ONLY'")
            safeAddColumn(db, TABLE_PROOFS, "challenge_prompt", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_PROOFS, "ai_reason", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_PROOFS, "ai_confidence", "REAL NOT NULL DEFAULT 0.0")
        }
        if (oldVersion < 3) {
            safeAddColumn(db, TABLE_TASKS, "assigned_role", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_TASKS, "challenge_token", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_TASKS, "proof_verdict_json", "TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 4) {
            safeAddColumn(db, TABLE_TASKS, "lamport_clock", "INTEGER NOT NULL DEFAULT 0")
            safeAddColumn(db, TABLE_TASKS, "origin_device_id", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_TASKS, "deleted_at_ms", "INTEGER NOT NULL DEFAULT 0")
            safeAddColumn(db, TABLE_PROOFS, "lamport_clock", "INTEGER NOT NULL DEFAULT 0")
            safeAddColumn(db, TABLE_PROOFS, "origin_device_id", "TEXT NOT NULL DEFAULT ''")
            safeAddColumn(db, TABLE_PROOFS, "deleted_at_ms", "INTEGER NOT NULL DEFAULT 0")
            createSyncTables(db)
            ensureIndexes(db)
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, col: String): Boolean {
        return try {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && c.getString(nameIdx) == col) return true
                }
            }
            false
        } catch (t: Throwable) {
            HabitatDiag.log("DB", "PRAGMA table_info($table) failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    private fun safeAddColumn(db: SQLiteDatabase, table: String, col: String, def: String) {
        if (hasColumn(db, table, col)) return
        try {
            db.execSQL("ALTER TABLE $table ADD COLUMN $col $def")
        } catch (t: Throwable) {
            HabitatDiag.log("DB", "ALTER TABLE $table ADD $col failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    @Synchronized
    fun getAllTasks(): List<UnifiedTaskItem> = queryTasks(includeTombstones = false)

    @Synchronized
    fun getAllTasksIncludingTombstones(): List<UnifiedTaskItem> = queryTasks(includeTombstones = true)

    private fun queryTasks(includeTombstones: Boolean): List<UnifiedTaskItem> {
        val result = ArrayList<UnifiedTaskItem>()
        val selection = if (includeTombstones) null else "deleted_at_ms = 0"
        readableDatabase.query(
            TABLE_TASKS,
            TASKS_PROJECTION,
            selection,
            null,
            null,
            null,
            TASK_ORDER_BY,
        ).use { c ->
            val cols = TaskCursorColumns(c)
            while (c.moveToNext()) {
                result.add(readTaskRow(c, cols))
            }
        }
        return result
    }

    @Synchronized
    fun getTaskById(taskId: String): UnifiedTaskItem? {
        readableDatabase.query(
            TABLE_TASKS,
            TASKS_PROJECTION,
            "task_id = ?",
            arrayOf(taskId),
            null,
            null,
            null,
            "1",
        ).use { c ->
            if (!c.moveToFirst()) return null
            return readTaskRow(c, TaskCursorColumns(c))
        }
    }

    private class TaskCursorColumns(c: Cursor) {
        val id = c.getColumnIndexOrThrow("task_id")
        val src = c.getColumnIndexOrThrow("source")
        val ext = c.getColumnIndexOrThrow("external_id")
        val listId = c.getColumnIndexOrThrow("list_id")
        val listTitle = c.getColumnIndexOrThrow("list_title")
        val title = c.getColumnIndexOrThrow("title")
        val notes = c.getColumnIndexOrThrow("notes")
        val dueLabel = c.getColumnIndexOrThrow("due_label")
        val dueMs = c.getColumnIndexOrThrow("due_ms")
        val dur = c.getColumnIndexOrThrow("duration_minutes")
        val preset = c.getColumnIndexOrThrow("focus_preset")
        val inc = c.getColumnIndexOrThrow("included_in_habitat")
        val status = c.getColumnIndexOrThrow("status")
        val proofPath = c.getColumnIndexOrThrow("proof_path")
        val proofHash = c.getColumnIndexOrThrow("proof_sha256")
        val proofAt = c.getColumnIndexOrThrow("proof_verified_at_ms")
        val reward = c.getColumnIndexOrThrow("reward_claimed")
        val proofReq = c.getColumnIndex("proof_required")
        val proofState = c.getColumnIndex("proof_verification_state")
        val challenge = c.getColumnIndex("proof_challenge_prompt")
        val reason = c.getColumnIndex("proof_ai_reason")
        val conf = c.getColumnIndex("proof_ai_confidence")
        val role = c.getColumnIndex("assigned_role")
        val token = c.getColumnIndex("challenge_token")
        val verdict = c.getColumnIndex("proof_verdict_json")
        val updatedAt = c.getColumnIndex("updated_at_ms")
        val lamport = c.getColumnIndex("lamport_clock")
        val originDev = c.getColumnIndex("origin_device_id")
        val deletedAt = c.getColumnIndex("deleted_at_ms")
        val calEvtId = c.getColumnIndex("linked_calendar_event_id")
        val calKey = c.getColumnIndex("linked_calendar_key")
        val localTime = c.getColumnIndex("local_time_of_day")
        val showOnCal = c.getColumnIndex("show_on_calendar")
        val syncPending = c.getColumnIndex("sync_pending")
        val pendingOp = c.getColumnIndex("pending_op")
    }

    private fun readTaskRow(c: Cursor, cols: TaskCursorColumns): UnifiedTaskItem {
        val srcName = c.getString(cols.src)
        val presetName = c.getString(cols.preset)
        val statusName = c.getString(cols.status)
        val stateName = if (cols.proofState >= 0) c.getString(cols.proofState).orEmpty() else ""
        return UnifiedTaskItem(
            id = c.getString(cols.id),
            source = TaskItemSource.entries.firstOrNull { it.name == srcName } ?: TaskItemSource.LOCAL,
            externalId = c.getString(cols.ext).orEmpty(),
            listId = c.getString(cols.listId).orEmpty(),
            listTitle = c.getString(cols.listTitle).orEmpty(),
            title = c.getString(cols.title).orEmpty(),
            notes = c.getString(cols.notes).orEmpty(),
            dueLabel = c.getString(cols.dueLabel).orEmpty(),
            dueMs = if (c.isNull(cols.dueMs)) null else c.getLong(cols.dueMs),
            durationMinutes = c.getInt(cols.dur).coerceIn(5, 240),
            focusPreset = TaskFocusPreset.entries.firstOrNull { it.name == presetName } ?: TaskFocusPreset.MCQ_SPRINT,
            includedInHabitat = c.getInt(cols.inc) != 0,
            status = UnifiedTaskStatus.entries.firstOrNull { it.name == statusName } ?: UnifiedTaskStatus.OPEN,
            proofPath = if (c.isNull(cols.proofPath)) null else c.getString(cols.proofPath),
            proofSha256 = if (c.isNull(cols.proofHash)) null else c.getString(cols.proofHash),
            proofVerifiedAtMs = if (c.isNull(cols.proofAt)) null else c.getLong(cols.proofAt),
            rewardClaimed = c.getInt(cols.reward) != 0,
            proofRequired = if (cols.proofReq >= 0) c.getInt(cols.proofReq) != 0 else false,
            proofVerificationState = ProofVerificationState.entries.firstOrNull { it.name == stateName }
                ?: ProofVerificationState.NONE,
            proofChallengePrompt = if (cols.challenge >= 0) c.getString(cols.challenge).orEmpty() else "",
            proofAiReason = if (cols.reason >= 0) c.getString(cols.reason).orEmpty() else "",
            proofAiConfidence = if (cols.conf >= 0) c.getFloat(cols.conf) else 0f,
            assignedRole = if (cols.role >= 0) c.getString(cols.role).orEmpty() else "",
            challengeToken = if (cols.token >= 0) c.getString(cols.token).orEmpty() else "",
            proofVerdictJson = if (cols.verdict >= 0) c.getString(cols.verdict).orEmpty() else "",
            updatedAtMs = if (cols.updatedAt >= 0) c.getLong(cols.updatedAt) else 0L,
            lamportClock = if (cols.lamport >= 0) c.getLong(cols.lamport) else 0L,
            originDeviceId = if (cols.originDev >= 0) c.getString(cols.originDev).orEmpty() else "",
            deletedAtMs = if (cols.deletedAt >= 0) c.getLong(cols.deletedAt) else 0L,
            linkedCalendarEventId = if (cols.calEvtId >= 0 && !c.isNull(cols.calEvtId)) c.getLong(cols.calEvtId) else null,
            linkedCalendarKey = if (cols.calKey >= 0) c.getString(cols.calKey).orEmpty() else "",
            localTimeOfDay = if (cols.localTime >= 0) c.getString(cols.localTime).orEmpty() else "",
            showOnCalendar = if (cols.showOnCal >= 0) c.getInt(cols.showOnCal) != 0 else false,
            syncPending = if (cols.syncPending >= 0) c.getInt(cols.syncPending) != 0 else false,
            pendingOp = if (cols.pendingOp >= 0) c.getString(cols.pendingOp).orEmpty() else "",
        )
    }

    @Synchronized
    fun upsertTask(item: UnifiedTaskItem, updatedAtMs: Long = System.currentTimeMillis()) {
        val cv = buildTaskValues(item, updatedAtMs)
        writableDatabase.insertWithOnConflict(TABLE_TASKS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Merges remote Google Tasks preserving local user choices (includedInHabitat, focusPreset,
     * durationMinutes, proofRequired, proof verification state, and rewardClaimed).
     * Skips unchanged rows and reuses a compiled [SQLiteStatement] for dirty/new inserts.
     */
    @Synchronized
    fun mergeGoogleTasks(remoteItems: List<UnifiedTaskItem>) {
        if (remoteItems.isEmpty()) return
        val existingById = getAllTasks().associateBy { it.id }
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var stmt: SQLiteStatement? = null
        db.beginTransaction()
        try {
            for (remote in remoteItems) {
                val existing = existingById[remote.id]
                val merged = if (existing != null) {
                    remote.copy(
                        durationMinutes = existing.durationMinutes,
                        focusPreset = existing.focusPreset,
                        includedInHabitat = existing.includedInHabitat,
                        status = if (existing.status == UnifiedTaskStatus.SKIPPED && remote.status == UnifiedTaskStatus.OPEN) {
                            UnifiedTaskStatus.SKIPPED
                        } else {
                            remote.status
                        },
                        proofPath = existing.proofPath,
                        proofSha256 = existing.proofSha256,
                        proofVerifiedAtMs = existing.proofVerifiedAtMs,
                        rewardClaimed = existing.rewardClaimed,
                        proofRequired = existing.proofRequired,
                        proofVerificationState = existing.proofVerificationState,
                        proofChallengePrompt = existing.proofChallengePrompt,
                        proofAiReason = existing.proofAiReason,
                        proofAiConfidence = existing.proofAiConfidence,
                        assignedRole = existing.assignedRole,
                        challengeToken = existing.challengeToken,
                        proofVerdictJson = existing.proofVerdictJson,
                        originDeviceId = existing.originDeviceId,
                        linkedCalendarEventId = existing.linkedCalendarEventId,
                        linkedCalendarKey = existing.linkedCalendarKey,
                        localTimeOfDay = existing.localTimeOfDay,
                        showOnCalendar = existing.showOnCalendar,
                        syncPending = existing.syncPending,
                        pendingOp = existing.pendingOp,
                    )
                } else {
                    remote
                }
                if (existing != null && existing == merged) continue
                val compiled = stmt ?: db.compileStatement(UPSERT_TASK_SQL).also { stmt = it }
                bindTaskStatement(compiled, merged, now)
                compiled.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            try {
                stmt?.close()
            } catch (t: Throwable) {
                HabitatDiag.log("DB", "close upsert stmt failed: ${t.javaClass.simpleName}: ${t.message}")
            }
            db.endTransaction()
        }
    }

    private fun bindTaskStatement(stmt: SQLiteStatement, item: UnifiedTaskItem, updatedAtMs: Long) {
        stmt.clearBindings()
        stmt.bindString(1, item.id)
        stmt.bindString(2, item.source.name)
        stmt.bindString(3, item.externalId)
        stmt.bindString(4, item.listId)
        stmt.bindString(5, item.listTitle)
        stmt.bindString(6, item.title)
        stmt.bindString(7, item.notes)
        stmt.bindString(8, item.dueLabel)
        if (item.dueMs != null) stmt.bindLong(9, item.dueMs) else stmt.bindNull(9)
        stmt.bindLong(10, item.durationMinutes.coerceIn(5, 240).toLong())
        stmt.bindString(11, item.focusPreset.name)
        stmt.bindLong(12, if (item.includedInHabitat) 1L else 0L)
        stmt.bindString(13, item.status.name)
        if (item.proofPath != null) stmt.bindString(14, item.proofPath) else stmt.bindNull(14)
        if (item.proofSha256 != null) stmt.bindString(15, item.proofSha256) else stmt.bindNull(15)
        if (item.proofVerifiedAtMs != null) stmt.bindLong(16, item.proofVerifiedAtMs) else stmt.bindNull(16)
        stmt.bindLong(17, if (item.rewardClaimed) 1L else 0L)
        stmt.bindLong(18, if (item.proofRequired) 1L else 0L)
        stmt.bindString(19, item.proofVerificationState.name)
        stmt.bindString(20, item.proofChallengePrompt)
        stmt.bindString(21, item.proofAiReason)
        stmt.bindDouble(22, item.proofAiConfidence.toDouble())
        stmt.bindString(23, item.assignedRole)
        stmt.bindString(24, item.challengeToken)
        stmt.bindString(25, item.proofVerdictJson)
        stmt.bindLong(26, updatedAtMs)
        stmt.bindLong(27, item.lamportClock)
        stmt.bindString(28, item.originDeviceId)
        stmt.bindLong(29, item.deletedAtMs)
        if (item.linkedCalendarEventId != null) stmt.bindLong(30, item.linkedCalendarEventId) else stmt.bindNull(30)
        stmt.bindString(31, item.linkedCalendarKey)
        stmt.bindString(32, item.localTimeOfDay)
        stmt.bindLong(33, if (item.showOnCalendar) 1L else 0L)
        stmt.bindLong(34, if (item.syncPending) 1L else 0L)
        stmt.bindString(35, item.pendingOp)
    }

    /** Soft-deletes multiple task IDs as tombstones (used when Google Tasks returns `deleted=true`). */
    @Synchronized
    fun softDeleteTasksByIds(taskIds: Collection<String>, deletedAtMs: Long = System.currentTimeMillis()) {
        if (taskIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("deleted_at_ms", deletedAtMs)
                put("updated_at_ms", deletedAtMs)
                put("sync_pending", 0)
                put("pending_op", "")
            }
            for (id in taskIds) {
                db.update(TABLE_TASKS, cv, "task_id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun deleteGoogleTasksForList(listId: String) {
        writableDatabase.delete(
            TABLE_TASKS,
            "source = ? AND list_id = ?",
            arrayOf(TaskItemSource.GOOGLE_TASK.name, listId),
        )
    }

    @Synchronized
    fun deleteTask(taskId: String) {
        writableDatabase.delete(TABLE_TASKS, "task_id = ?", arrayOf(taskId))
    }

    /** Soft-deletes a task by stamping a tombstone so peer devices never resurrect it on sync. */
    @Synchronized
    fun softDeleteTask(
        taskId: String,
        lamportClock: Long,
        originDeviceId: String,
        deletedAtMs: Long = System.currentTimeMillis(),
    ) {
        val cv = ContentValues().apply {
            put("deleted_at_ms", deletedAtMs)
            put("updated_at_ms", deletedAtMs)
            put("lamport_clock", lamportClock)
            put("origin_device_id", originDeviceId)
        }
        writableDatabase.update(TABLE_TASKS, cv, "task_id = ?", arrayOf(taskId))
    }

    /** Soft-deletes a proof record via tombstone (preserves history against peer resurrection). */
    @Synchronized
    fun softDeleteProofRecord(
        targetId: String,
        lamportClock: Long,
        originDeviceId: String,
        deletedAtMs: Long = System.currentTimeMillis(),
    ) {
        val cv = ContentValues().apply {
            put("deleted_at_ms", deletedAtMs)
            put("lamport_clock", lamportClock)
            put("origin_device_id", originDeviceId)
        }
        writableDatabase.update(TABLE_PROOFS, cv, "target_id = ?", arrayOf(targetId))
        val taskCv = ContentValues().apply {
            putNull("proof_path")
            putNull("proof_sha256")
            put("proof_verification_state", ProofVerificationState.NONE.name)
            put("proof_ai_reason", "")
            put("proof_ai_confidence", 0.0)
            put("updated_at_ms", deletedAtMs)
            put("lamport_clock", lamportClock)
            put("origin_device_id", originDeviceId)
        }
        writableDatabase.update(TABLE_TASKS, taskCv, "task_id = ?", arrayOf(targetId))
    }

    data class OutboxRow(
        val outboxId: Long,
        val entityType: String,
        val entityId: String,
        val payloadJson: String,
        val lamportClock: Long,
        val createdAtMs: Long,
        val attempts: Int,
    )

    @Synchronized
    fun enqueueOutbox(
        entityType: String,
        entityId: String,
        payloadJson: String,
        lamportClock: Long,
        createdAtMs: Long = System.currentTimeMillis(),
    ): Long {
        val cv = ContentValues().apply {
            put("entity_type", entityType)
            put("entity_id", entityId)
            put("payload_json", payloadJson)
            put("lamport_clock", lamportClock)
            put("created_at_ms", createdAtMs)
            put("attempts", 0)
        }
        return writableDatabase.insert(TABLE_SYNC_OUTBOX, null, cv)
    }

    @Synchronized
    fun readOutboxBatch(limit: Int = 100): List<OutboxRow> {
        val out = ArrayList<OutboxRow>()
        readableDatabase.query(
            TABLE_SYNC_OUTBOX,
            OUTBOX_PROJECTION,
            null,
            null,
            null,
            null,
            "lamport_clock ASC, outbox_id ASC",
            limit.coerceIn(1, 500).toString(),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    OutboxRow(
                        outboxId = c.getLong(0),
                        entityType = c.getString(1),
                        entityId = c.getString(2),
                        payloadJson = c.getString(3),
                        lamportClock = c.getLong(4),
                        createdAtMs = c.getLong(5),
                        attempts = c.getInt(6),
                    ),
                )
            }
        }
        return out
    }

    @Synchronized
    fun countOutbox(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_SYNC_OUTBOX", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    @Synchronized
    fun deleteOutboxIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement("DELETE FROM $TABLE_SYNC_OUTBOX WHERE outbox_id = ?")
            try {
                for (id in ids) {
                    stmt.clearBindings()
                    stmt.bindLong(1, id)
                    stmt.executeUpdateDelete()
                }
            } finally {
                stmt.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun getSyncStateValue(key: String): String? {
        readableDatabase.query(
            TABLE_SYNC_STATE,
            arrayOf("value"),
            "key = ?",
            arrayOf(key),
            null,
            null,
            null,
            "1",
        ).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    @Synchronized
    fun setSyncStateValue(key: String, value: String, updatedAtMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("key", key)
            put("value", value)
            put("updated_at_ms", updatedAtMs)
        }
        writableDatabase.insertWithOnConflict(TABLE_SYNC_STATE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun getAllProofRecords(): Map<String, ProofRecord> {
        val map = mutableMapOf<String, ProofRecord>()
        readableDatabase.query(TABLE_PROOFS, PROOFS_PROJECTION, "deleted_at_ms = 0", null, null, null, null).use { c ->
            val iId = c.getColumnIndexOrThrow("target_id")
            val iKind = c.getColumnIndexOrThrow("target_kind")
            val iTitle = c.getColumnIndexOrThrow("target_title")
            val iPath = c.getColumnIndexOrThrow("file_path")
            val iHash = c.getColumnIndexOrThrow("sha256")
            val iSize = c.getColumnIndexOrThrow("byte_size")
            val iAt = c.getColumnIndexOrThrow("verified_at_ms")
            val iClaimed = c.getColumnIndexOrThrow("reward_claimed")
            val iState = c.getColumnIndex("verification_state")
            val iChallenge = c.getColumnIndex("challenge_prompt")
            val iReason = c.getColumnIndex("ai_reason")
            val iConf = c.getColumnIndex("ai_confidence")
            while (c.moveToNext()) {
                val id = c.getString(iId)
                val stateName = if (iState >= 0) c.getString(iState).orEmpty() else ""
                map[id] = ProofRecord(
                    targetId = id,
                    targetKind = c.getString(iKind),
                    targetTitle = c.getString(iTitle),
                    filePath = c.getString(iPath),
                    sha256 = c.getString(iHash),
                    byteSize = c.getLong(iSize),
                    verifiedAtMs = c.getLong(iAt),
                    rewardClaimed = c.getInt(iClaimed) != 0,
                    verificationState = ProofVerificationState.entries.firstOrNull { it.name == stateName }
                        ?: ProofVerificationState.LOCAL_HASH_ONLY,
                    challengePrompt = if (iChallenge >= 0) c.getString(iChallenge).orEmpty() else "",
                    aiReason = if (iReason >= 0) c.getString(iReason).orEmpty() else "",
                    aiConfidence = if (iConf >= 0) c.getFloat(iConf) else 0f,
                )
            }
        }
        return map
    }

    /**
     * Records a photo-proof attempt with explicit [verificationState].
     * Grants reward (`reward_claimed = 1`) and marks task `COMPLETED` strictly ONCE,
     * and ONLY when [claimReward] is `true` (e.g. `AI_VERIFIED` or non-proof-gated local proof).
     * For `PENDING_AI` / `REJECTED`, the photo + hash + challenge are saved safely with zero reward payout.
     */
    @Synchronized
    fun recordProofOutcome(
        targetId: String,
        targetKind: String,
        targetTitle: String,
        filePath: String,
        sha256: String,
        byteSize: Long,
        verificationState: ProofVerificationState,
        challengePrompt: String = "",
        aiReason: String = "",
        aiConfidence: Float = 0f,
        claimReward: Boolean,
        verifiedAtMs: Long = System.currentTimeMillis(),
        proofVerdictJson: String = "",
    ): Boolean {
        val db = writableDatabase
        var newlyClaimed = false
        db.beginTransaction()
        try {
            var alreadyClaimed = false
            db.query(
                TABLE_PROOFS,
                arrayOf("reward_claimed"),
                "target_id = ?",
                arrayOf(targetId),
                null,
                null,
                null,
            ).use { c ->
                if (c.moveToFirst()) {
                    alreadyClaimed = c.getInt(0) != 0
                }
            }
            val finalClaimedFlag = alreadyClaimed || claimReward
            val cv = ContentValues().apply {
                put("target_id", targetId)
                put("target_kind", targetKind)
                put("target_title", targetTitle)
                put("file_path", filePath)
                put("sha256", sha256)
                put("byte_size", byteSize)
                put("verified_at_ms", verifiedAtMs)
                put("reward_claimed", if (finalClaimedFlag) 1 else 0)
                put("verification_state", verificationState.name)
                put("challenge_prompt", challengePrompt)
                put("ai_reason", aiReason)
                put("ai_confidence", aiConfidence)
            }
            db.insertWithOnConflict(TABLE_PROOFS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            val taskCv = ContentValues().apply {
                put("proof_path", filePath)
                put("proof_sha256", sha256)
                put("proof_verified_at_ms", verifiedAtMs)
                put("proof_verification_state", verificationState.name)
                put("proof_challenge_prompt", challengePrompt)
                put("proof_ai_reason", aiReason)
                put("proof_ai_confidence", aiConfidence)
                if (proofVerdictJson.isNotBlank()) put("proof_verdict_json", proofVerdictJson)
                put("updated_at_ms", verifiedAtMs)
                if (finalClaimedFlag) put("reward_claimed", 1)
                if (claimReward) put("status", UnifiedTaskStatus.COMPLETED.name)
            }
            db.update(TABLE_TASKS, taskCv, "task_id = ?", arrayOf(targetId))

            newlyClaimed = claimReward && !alreadyClaimed
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return newlyClaimed
    }

    /** Backwards-compatible wrapper for idempotent local proof claim. */
    @Synchronized
    fun recordProofAndClaimOnce(
        targetId: String,
        targetKind: String,
        targetTitle: String,
        filePath: String,
        sha256: String,
        byteSize: Long,
        verifiedAtMs: Long = System.currentTimeMillis(),
    ): Boolean = recordProofOutcome(
        targetId = targetId,
        targetKind = targetKind,
        targetTitle = targetTitle,
        filePath = filePath,
        sha256 = sha256,
        byteSize = byteSize,
        verificationState = ProofVerificationState.LOCAL_HASH_ONLY,
        claimReward = true,
        verifiedAtMs = verifiedAtMs,
    )

    private fun buildTaskValues(item: UnifiedTaskItem, updatedAtMs: Long): ContentValues = ContentValues().apply {
        put("task_id", item.id)
        put("source", item.source.name)
        put("external_id", item.externalId)
        put("list_id", item.listId)
        put("list_title", item.listTitle)
        put("title", item.title)
        put("notes", item.notes)
        put("due_label", item.dueLabel)
        if (item.dueMs != null) put("due_ms", item.dueMs) else putNull("due_ms")
        put("duration_minutes", item.durationMinutes.coerceIn(5, 240))
        put("focus_preset", item.focusPreset.name)
        put("included_in_habitat", if (item.includedInHabitat) 1 else 0)
        put("status", item.status.name)
        if (item.proofPath != null) put("proof_path", item.proofPath) else putNull("proof_path")
        if (item.proofSha256 != null) put("proof_sha256", item.proofSha256) else putNull("proof_sha256")
        if (item.proofVerifiedAtMs != null) put("proof_verified_at_ms", item.proofVerifiedAtMs) else putNull("proof_verified_at_ms")
        put("reward_claimed", if (item.rewardClaimed) 1 else 0)
        put("proof_required", if (item.proofRequired) 1 else 0)
        put("proof_verification_state", item.proofVerificationState.name)
        put("proof_challenge_prompt", item.proofChallengePrompt)
        put("proof_ai_reason", item.proofAiReason)
        put("proof_ai_confidence", item.proofAiConfidence)
        put("assigned_role", item.assignedRole)
        put("challenge_token", item.challengeToken)
        put("proof_verdict_json", item.proofVerdictJson)
        put("updated_at_ms", updatedAtMs)
        put("lamport_clock", item.lamportClock)
        put("origin_device_id", item.originDeviceId)
        put("deleted_at_ms", item.deletedAtMs)
        if (item.linkedCalendarEventId != null) put("linked_calendar_event_id", item.linkedCalendarEventId) else putNull("linked_calendar_event_id")
        put("linked_calendar_key", item.linkedCalendarKey)
        put("local_time_of_day", item.localTimeOfDay)
        put("show_on_calendar", if (item.showOnCalendar) 1 else 0)
        put("sync_pending", if (item.syncPending) 1 else 0)
        put("pending_op", item.pendingOp)
    }

    companion object {
        private const val DB_NAME = "habitat_tasks_proofs.db"
        const val DB_VERSION = 4
        private const val TABLE_TASKS = "habitat_tasks"
        private const val TABLE_PROOFS = "proof_verifications"
        private const val TABLE_SYNC_OUTBOX = "sync_outbox"
        private const val TABLE_SYNC_STATE = "sync_state"
        private const val TASK_ORDER_BY =
            "CASE status WHEN 'OPEN' THEN 0 WHEN 'SKIPPED' THEN 1 ELSE 2 END ASC, included_in_habitat DESC, updated_at_ms DESC"

        private val OUTBOX_PROJECTION = arrayOf(
            "outbox_id",
            "entity_type",
            "entity_id",
            "payload_json",
            "lamport_clock",
            "created_at_ms",
            "attempts",
        )

        private val TASKS_PROJECTION = arrayOf(
            "task_id",
            "source",
            "external_id",
            "list_id",
            "list_title",
            "title",
            "notes",
            "due_label",
            "due_ms",
            "duration_minutes",
            "focus_preset",
            "included_in_habitat",
            "status",
            "proof_path",
            "proof_sha256",
            "proof_verified_at_ms",
            "reward_claimed",
            "proof_required",
            "proof_verification_state",
            "proof_challenge_prompt",
            "proof_ai_reason",
            "proof_ai_confidence",
            "assigned_role",
            "challenge_token",
            "proof_verdict_json",
            "updated_at_ms",
            "lamport_clock",
            "origin_device_id",
            "deleted_at_ms",
            "linked_calendar_event_id",
            "linked_calendar_key",
            "local_time_of_day",
            "show_on_calendar",
            "sync_pending",
            "pending_op",
        )

        private val PROOFS_PROJECTION = arrayOf(
            "target_id",
            "target_kind",
            "target_title",
            "file_path",
            "sha256",
            "byte_size",
            "verified_at_ms",
            "reward_claimed",
            "verification_state",
            "challenge_prompt",
            "ai_reason",
            "ai_confidence",
        )

        private const val UPSERT_TASK_SQL =
            "INSERT OR REPLACE INTO $TABLE_TASKS (" +
                "task_id, source, external_id, list_id, list_title, title, notes, due_label, due_ms, " +
                "duration_minutes, focus_preset, included_in_habitat, status, proof_path, proof_sha256, " +
                "proof_verified_at_ms, reward_claimed, proof_required, proof_verification_state, " +
                "proof_challenge_prompt, proof_ai_reason, proof_ai_confidence, assigned_role, " +
                "challenge_token, proof_verdict_json, updated_at_ms, lamport_clock, origin_device_id, deleted_at_ms, " +
                "linked_calendar_event_id, linked_calendar_key, local_time_of_day, show_on_calendar, sync_pending, pending_op" +
                ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

        @Volatile
        private var instance: HabitatTasksDatabase? = null

        fun getInstance(context: Context): HabitatTasksDatabase =
            instance ?: synchronized(this) {
                instance ?: HabitatTasksDatabase(context.applicationContext).also { instance = it }
            }
    }
}
