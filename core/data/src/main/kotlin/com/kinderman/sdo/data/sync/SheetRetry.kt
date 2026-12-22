package com.kinderman.sdo.data.sync

import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import kotlin.random.Random

/**
 * Persist retry metadata in the existing local-only error field. Keep the original intent
 * pending so replay and receipt lookup retain its exact operation ID and target values.
 */
internal object SheetRetry {
    private const val PREFIX = "retry-v1:"
    private const val STOP = "retry-v1:paused"
    private val delays = listOf(5_000L, 15_000L, 60_000L, 300_000L, 900_000L)

    fun paused(error: String): Boolean = error == STOP

    fun waiting(intent: SheetIntent, now: Long): Boolean {
        if (paused(intent.error)) return true
        val remaining = intent.error.substringAfter(PREFIX, "").substringAfter(':', "").toLongOrNull()
            ?.minus(now) ?: return false
        return remaining in 1L..(delays.last() * 2)
    }

    fun failure(intent: SheetIntent, now: Long, transient: Boolean): SheetIntent {
        val previous = intent.error.substringAfter(PREFIX, "").substringBefore(':').toIntOrNull() ?: 0
        val delay = delays.getOrNull(previous)
        val marker = if (transient && delay != null) {
            val next = now + delay + Random.nextLong(delay / 5)
            "$PREFIX${previous + 1}:$next"
        } else {
            STOP
        }
        return intent.copy(status = SheetIntentStatus.PENDING, error = marker, updatedAt = now)
    }
}
