package com.habitat.companion.core.sync

import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Reader
import java.io.Writer

/**
 * Streaming `.jsonl` import/export codec sharing the exact same [SyncDeltaEnvelope] schema
 * and [SyncMergeEngine] rules (works cleanly with LocalSend or manual file transfers).
 */
object JsonlSyncCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportEnvelope(envelope: SyncDeltaEnvelope, writer: Writer) {
        val bw = if (writer is BufferedWriter) writer else BufferedWriter(writer, 16 * 1024)
        val sanitized = envelope.copy(
            sharedPrefsSnapshot = SyncMergeEngine.sanitizeSharedPrefs(envelope.sharedPrefsSnapshot),
        )
        bw.write(json.encodeToString(SyncDeltaEnvelope.serializer(), sanitized))
        bw.newLine()
        bw.flush()
    }

    fun importEnvelopes(reader: Reader): List<SyncDeltaEnvelope> {
        val br = if (reader is BufferedReader) reader else BufferedReader(reader, 16 * 1024)
        val out = ArrayList<SyncDeltaEnvelope>()
        var line = br.readLine()
        while (line != null) {
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && trimmed.startsWith("{")) {
                runCatching {
                    json.decodeFromString(SyncDeltaEnvelope.serializer(), trimmed)
                }.onSuccess { env ->
                    out.add(
                        env.copy(
                            sharedPrefsSnapshot = SyncMergeEngine.sanitizeSharedPrefs(env.sharedPrefsSnapshot),
                        ),
                    )
                }
            }
            line = br.readLine()
        }
        return out
    }
}
