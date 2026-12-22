package com.kinderman.sdo.data.sync

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/** A token per in-flight call keeps overlapping requests independent, even on one sheet. */
internal class SheetTransfers {
    private val sequence = AtomicLong()
    val active = MutableStateFlow<Map<Long, Pair<String, String>>>(emptyMap())

    suspend fun <T> track(
        uid: String,
        sheetId: String,
        kind: String,
        action: suspend () -> T,
    ): T {
        val token = sequence.incrementAndGet()
        val start = SystemClock.elapsedRealtime()
        active.update { it + (token to (uid to sheetId)) }
        val tag = "call=$token kind=$kind sheet=${sheetId.hashCode()}"
        Log.d("SDO_SYNC", "start $tag")
        var completed = false
        try {
            // A legitimate missing remote document is different from a timed-out read.
            val result = withTimeoutOrNull(60_000L) { TransferResult(action()) }
                ?: throw SparkTransientNetworkException("Tempo limite de sincronização excedido.")
            completed = true
            return result.value
        } finally {
            active.update { it - token }
            Log.d("SDO_SYNC", "end $tag completed=$completed ms=${SystemClock.elapsedRealtime() - start}")
        }
    }

    private data class TransferResult<T>(val value: T)
}
