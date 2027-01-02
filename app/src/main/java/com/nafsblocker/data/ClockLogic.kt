package com.nafsblocker.data

import java.util.TimeZone

enum class ClockCause { NONE, ROLLBACK, JUMP, ZONE }

/**
 * The anchor (lastObserved*, zone, anchorBoot) is the last clock reading that was trusted.
 * It does not move while tampering is detected.
 */
data class ClockState(
    val lastObservedEpochMs: Long = 0,
    val lastObservedElapsedMs: Long = 0,
    val zoneId: String = "",
    val anchorBoot: Int = 0,
    val checkElapsedMs: Long = 0,
    val checkBoot: Int = 0,
    val cause: ClockCause = ClockCause.NONE,
    /** Running time left until a changed clock is accepted as the new normal. */
    val holdLeftMs: Long = 0
) {
    val clockTamperDetected get() = cause != ClockCause.NONE

    /** What the time should be, or null after a reboot, when it cannot be known. */
    fun trustedNow(nowElapsedMs: Long): Long? =
        if (checkBoot == anchorBoot) lastObservedEpochMs + nowElapsedMs - lastObservedElapsedMs else null
}

/** [creditMs] is the real time that pending countdowns may move forward by. */
data class ClockResult(val state: ClockState, val creditMs: Long)

object ClockLogic {
    const val ROLLBACK_TOLERANCE_MS = 60_000L
    const val JUMP_TOLERANCE_MS = 10 * 60_000L
    const val HOLD_MS = 24 * 60 * 60_000L

    fun recordAndValidateClock(
        old: ClockState, nowEpochMs: Long, nowElapsedMs: Long, boot: Int, zoneId: String, locksActive: Boolean
    ): ClockResult {
        val trusted = ClockState(nowEpochMs, nowElapsedMs, zoneId, boot, nowElapsedMs, boot)
        if (old.lastObservedEpochMs == 0L) return ClockResult(trusted, 0)

        // elapsedRealtime restarts at boot. Time with the phone off is never counted.
        val passed = if (boot == old.checkBoot) (nowElapsedMs - old.checkElapsedMs).coerceAtLeast(0) else nowElapsedMs
        val expected = if (boot == old.anchorBoot) old.lastObservedEpochMs + nowElapsedMs - old.lastObservedElapsedMs else null
        val sameOffset = offset(zoneId, nowEpochMs) == offset(old.zoneId, nowEpochMs)

        if (!old.clockTamperDetected) {
            val cause = when {
                !locksActive -> ClockCause.NONE
                nowEpochMs < old.lastObservedEpochMs - ROLLBACK_TOLERANCE_MS -> ClockCause.ROLLBACK
                expected != null && nowEpochMs - expected > JUMP_TOLERANCE_MS -> ClockCause.JUMP
                !sameOffset -> ClockCause.ZONE
                else -> ClockCause.NONE
            }
            if (cause == ClockCause.NONE) return ClockResult(trusted, passed)
            return ClockResult(old.copy(checkElapsedMs = nowElapsedMs, checkBoot = boot, cause = cause, holdLeftMs = HOLD_MS), 0)
        }

        val restored = when {
            !sameOffset -> false
            expected != null -> nowEpochMs in (expected - ROLLBACK_TOLERANCE_MS)..(expected + JUMP_TOLERANCE_MS)
            old.cause == ClockCause.ROLLBACK -> nowEpochMs >= old.lastObservedEpochMs - ROLLBACK_TOLERANCE_MS
            else -> old.cause == ClockCause.ZONE
        }
        val holdLeft = old.holdLeftMs - passed
        if (restored || holdLeft <= 0 || !locksActive) return ClockResult(trusted, 0)
        return ClockResult(old.copy(checkElapsedMs = nowElapsedMs, checkBoot = boot, holdLeftMs = holdLeft), 0)
    }

    private fun offset(zoneId: String, at: Long) = TimeZone.getTimeZone(zoneId).getOffset(at)
}
