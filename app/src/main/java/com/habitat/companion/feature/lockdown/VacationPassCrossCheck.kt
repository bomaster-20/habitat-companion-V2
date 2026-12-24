package com.habitat.companion.feature.lockdown

import androidx.compose.runtime.Immutable
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.tasks.CalendarLinkStatus
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.feature.tasks.CalendarSnapshot
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.ui.state.HabitatUiState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Verdict state for each gate in the Day / Vacation Pass cross-check. */
enum class CrossCheckGateStatus {
    PENDING,
    CHECKING,
    PASSED,
    BLOCKED,
}

/** Single inspectable check row (`Calendar`, `Tasks`, or `Gemini Risk`) shown inside [PassConfirmSheet]. */
@Immutable
data class CrossCheckGateResult(
    val name: String,
    val status: CrossCheckGateStatus,
    val detail: String,
)

/** Combined Day / Vacation Pass cross-check outcome stored on [HabitatUiState]. */
@Immutable
data class VacationPassCheckResult(
    val checkedAtMs: Long = 0L,
    val isChecking: Boolean = false,
    val allowed: Boolean = false,
    val calendarGate: CrossCheckGateResult = CrossCheckGateResult(
        name = "Calendar",
        status = CrossCheckGateStatus.PENDING,
        detail = "Checking remaining classes & study blocks…",
    ),
    val tasksGate: CrossCheckGateResult = CrossCheckGateResult(
        name = "Tasks",
        status = CrossCheckGateStatus.PENDING,
        detail = "Checking overdue & proof-gated tasks…",
    ),
    val geminiGate: CrossCheckGateResult = CrossCheckGateResult(
        name = "Gemini Risk",
        status = CrossCheckGateStatus.PENDING,
        detail = "Awaiting live Gemini schedule risk check…",
    ),
    val headline: String = "Cross-check required before Day Pass purchase.",
)

/**
 * Mandatory fail-closed Vacation / Day-Pass cross-check engine.
 *
 * A Day Pass stays blocked until ALL three gates pass:
 * 1. **Calendar:** Zero remaining today `MANDATORY_CLASS` or `DEEP_STUDY` events.
 * 2. **Tasks:** Zero open today/overdue/scheduled or proof-required tasks.
 * 3. **Gemini Risk:** Live AI check returns `safe_to_grant == true` (missing key, offline,
 *    timeout, HTTP error, or unparseable JSON strictly fail-closed as `BLOCKED`).
 */
object VacationPassCrossCheckEngine {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun evaluateCalendarGate(
        calendarSnapshot: CalendarSnapshot,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CrossCheckGateResult {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val todayIso = today.toString()
        val remainingMandatory = calendarSnapshot.agenda.filter { ev ->
            val isStudyOrClass = ev.role == CalendarRole.MANDATORY_CLASS || ev.role == CalendarRole.DEEP_STUDY
            if (!isStudyOrClass || ev.isFreeGap) return@filter false
            val matchesToday = ev.localDateIso == todayIso ||
                (ev.startMs > 0L && Instant.ofEpochMilli(ev.startMs).atZone(zoneId).toLocalDate() == today)
            val notEndedYet = ev.endMs <= 0L || ev.endMs > nowMs
            matchesToday && notEndedYet
        }
        if (remainingMandatory.isNotEmpty()) {
            val firstTitle = remainingMandatory.first().title
            return CrossCheckGateResult(
                name = "Calendar",
                status = CrossCheckGateStatus.BLOCKED,
                detail = "${remainingMandatory.size} remaining class/study event(s) today (next: $firstTitle).",
            )
        }
        val statusNote = if (calendarSnapshot.status == CalendarLinkStatus.LINKED ||
            calendarSnapshot.status == CalendarLinkStatus.MOCK_LINKED
        ) {
            "0 class or study events remaining today."
        } else {
            "0 blocking events cached (Calendar offline)."
        }
        return CrossCheckGateResult(
            name = "Calendar",
            status = CrossCheckGateStatus.PASSED,
            detail = statusNote,
        )
    }

    fun evaluateTasksGate(
        tasks: List<UnifiedTaskItem>,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CrossCheckGateResult {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val todayIso = today.toString()
        val blocking = tasks.filter { task ->
            if (task.status != UnifiedTaskStatus.OPEN || task.deletedAtMs > 0L) return@filter false
            val dueDateMatch = task.dueMs?.let { due ->
                Instant.ofEpochMilli(due).atZone(zoneId).toLocalDate() <= today
            } ?: false
            val labelDateMatch = runCatching {
                task.dueLabel.isNotBlank() && LocalDate.parse(task.dueLabel.trim()) <= today
            }.getOrDefault(false)
            val scheduledToday = task.dueLabel.equals("Today", ignoreCase = true) ||
                task.dueLabel.startsWith(todayIso)
            task.proofRequired || dueDateMatch || labelDateMatch || scheduledToday || task.localTimeOfDay.isNotBlank()
        }
        if (blocking.isNotEmpty()) {
            val first = blocking.first().title
            return CrossCheckGateResult(
                name = "Tasks",
                status = CrossCheckGateStatus.BLOCKED,
                detail = "${blocking.size} critical/due task(s) still open (e.g. $first).",
            )
        }
        return CrossCheckGateResult(
            name = "Tasks",
            status = CrossCheckGateStatus.PASSED,
            detail = "No overdue, today-scheduled, or proof-gated tasks open.",
        )
    }

    fun buildGeminiRiskRequestJson(
        calendarSnapshot: CalendarSnapshot,
        tasks: List<UnifiedTaskItem>,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zonedNow = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val openTasks = tasks.filter { it.status == UnifiedTaskStatus.OPEN && it.deletedAtMs == 0L }
            .take(15)
            .joinToString("; ") { t ->
                "${t.title}${if (t.proofRequired) " [PROOF_REQ]" else ""}${if (t.dueLabel.isNotBlank()) " (${t.dueLabel})" else ""}"
            }
            .ifBlank { "None" }
        val agendaSummary = calendarSnapshot.agenda
            .take(12)
            .joinToString("; ") { ev ->
                "${ev.title} [${ev.role.shortLabel}] ${ev.timeLabel}"
            }
            .ifBlank { "No calendar events loaded" }

        val prompt = """
            You are auditing whether a student using a distraction-blocking companion should be granted an all-day Vacation/Day Pass right now (${zonedNow.dayOfWeek}, ${zonedNow.toLocalDate()} ${zonedNow.toLocalTime().withSecond(0).withNano(0)}).
            Strict rules:
            - Return safe_to_grant=false if there are pending exams, mandatory classes, unfinished proof-gated tasks, or clear study risk today.
            - Return safe_to_grant=true only if remaining commitments look clear enough for a legitimate rest/vacation day.

            Calendar agenda: $agendaSummary
            Open tasks: $openTasks

            Respond ONLY with valid JSON:
            {"safe_to_grant": boolean, "risk_level": "LOW" | "MEDIUM" | "HIGH", "reason": "short one-sentence explanation"}
        """.trimIndent()

        val root = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", prompt) })
                                },
                            )
                        },
                    )
                },
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                },
            )
        }
        return jsonParser.encodeToString(root)
    }

    fun parseGeminiRiskResponse(candidateText: String): CrossCheckGateResult {
        val cleaned = candidateText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (cleaned.isEmpty()) {
            return CrossCheckGateResult(
                name = "Gemini Risk",
                status = CrossCheckGateStatus.BLOCKED,
                detail = "Gemini returned empty risk assessment (fail-closed).",
            )
        }
        return try {
            val obj = jsonParser.parseToJsonElement(cleaned).jsonObject
            val safe = (obj["safe_to_grant"] as? JsonPrimitive)?.booleanOrNull
                ?: return CrossCheckGateResult(
                    name = "Gemini Risk",
                    status = CrossCheckGateStatus.BLOCKED,
                    detail = "Malformed AI verdict: missing safe_to_grant boolean (fail-closed).",
                )
            val riskLevel = (obj["risk_level"] as? JsonPrimitive)?.content?.trim().orEmpty()
                .ifBlank { if (safe) "LOW" else "HIGH" }
            val reason = (obj["reason"] as? JsonPrimitive)?.content?.trim().orEmpty()
                .ifBlank { if (safe) "No urgent study risk detected." else "Study commitments remain today." }
            CrossCheckGateResult(
                name = "Gemini Risk",
                status = if (safe) CrossCheckGateStatus.PASSED else CrossCheckGateStatus.BLOCKED,
                detail = "[$riskLevel] $reason",
            )
        } catch (t: Throwable) {
            CrossCheckGateResult(
                name = "Gemini Risk",
                status = CrossCheckGateStatus.BLOCKED,
                detail = "Unparseable Gemini verdict (${t.javaClass.simpleName}) — fail-closed.",
            )
        }
    }

    fun combineChecks(
        calendarGate: CrossCheckGateResult,
        tasksGate: CrossCheckGateResult,
        geminiGate: CrossCheckGateResult,
        checkedAtMs: Long,
    ): VacationPassCheckResult {
        val allowed = calendarGate.status == CrossCheckGateStatus.PASSED &&
            tasksGate.status == CrossCheckGateStatus.PASSED &&
            geminiGate.status == CrossCheckGateStatus.PASSED
        val blockers = listOf(calendarGate, tasksGate, geminiGate)
            .filter { it.status != CrossCheckGateStatus.PASSED }
        val headline = if (allowed) {
            "All 3 gates passed · Safe to activate Day Pass."
        } else {
            val firstBlocker = blockers.firstOrNull()
            "Day Pass blocked (${blockers.size}/3): ${firstBlocker?.name} — ${firstBlocker?.detail}"
        }
        return VacationPassCheckResult(
            checkedAtMs = checkedAtMs,
            isChecking = false,
            allowed = allowed,
            calendarGate = calendarGate,
            tasksGate = tasksGate,
            geminiGate = geminiGate,
            headline = headline,
        )
    }

    suspend fun verify(
        state: HabitatUiState,
        verifier: GeminiProofVerifier?,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): VacationPassCheckResult {
        val calGate = evaluateCalendarGate(state.calendarSnapshot, nowMs, zoneId)
        val taskGate = evaluateTasksGate(state.unifiedTasksSnapshot.items, nowMs, zoneId)
        val geminiGate = if (verifier == null) {
            CrossCheckGateResult(
                name = "Gemini Risk",
                status = CrossCheckGateStatus.BLOCKED,
                detail = "Gemini verifier unavailable — add API key in Settings → AI Proof (fail-closed).",
            )
        } else {
            val requestJson = buildGeminiRiskRequestJson(
                calendarSnapshot = state.calendarSnapshot,
                tasks = state.unifiedTasksSnapshot.items,
                nowMs = nowMs,
                zoneId = zoneId,
            )
            when (val raw = verifier.generateRawContent(requestJson)) {
                is GeminiProofVerifier.RawGenerateResult.Ok -> parseGeminiRiskResponse(raw.candidateText)
                is GeminiProofVerifier.RawGenerateResult.Error -> {
                    val msg = if (raw.needsApiKey) {
                        "Gemini API key missing — add key in Settings → AI Proof (fail-closed)."
                    } else {
                        "Gemini check unavailable (${raw.message}) — fail-closed."
                    }
                    CrossCheckGateResult(
                        name = "Gemini Risk",
                        status = CrossCheckGateStatus.BLOCKED,
                        detail = msg,
                    )
                }
            }
        }
        return combineChecks(calGate, taskGate, geminiGate, nowMs)
    }
}
