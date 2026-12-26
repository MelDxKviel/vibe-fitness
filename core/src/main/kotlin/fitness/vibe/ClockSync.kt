package fitness.vibe

import kotlinx.serialization.Serializable

/** Separate from the workout archive so compression and Room writes do not affect the sample. */
@Serializable
data class ClockSignal(
    val sessionId: String,
    val nonce: String = uid(),
    val ownerTime: Long? = null,
    val processingMs: Long = 0
)

data class ClockProbe(val peer: String, val request: ClockSignal, val sentElapsed: Long) {
    /** Elapsed times measure the round trip, wall times locate the owner's deadlines. */
    fun offset(source: String, reply: ClockSignal, receivedElapsed: Long, localNow: Long): Long? {
        if (peer != source || request.nonce != reply.nonce || request.sessionId != reply.sessionId) return null
        val ownerNow = reply.ownerTime ?: return null
        val roundTrip = receivedElapsed - sentElapsed
        if (roundTrip !in 0..5_000 || reply.processingMs !in 0..roundTrip) return null
        val transit = roundTrip - reply.processingMs
        if (transit > 2_000 || ownerNow <= 0 || localNow <= 0) return null
        val offset = ownerNow - localNow + transit / 2
        return offset.takeIf { it in -86_400_000L..86_400_000L }
    }
}

fun Session.ownerTime(side: Side, localNow: Long, calibratedId: String?, offset: Long): Long =
    if (owner != side && id == calibratedId && ended == 0L) localNow + offset else localNow

/** Duration rounds down, a countdown rounds up. Wake when either display changes. */
fun Session.nextTick(now: Long): Long {
    val durationTick = 1000 - (now - started - pausedMs).coerceAtLeast(0) % 1000
    val left = maxOf(restUntil, timerUntil) - now
    val countdownTick = if (left > 0) 1 + (left - 1) % 1000 else 1000
    return minOf(durationTick, countdownTick).coerceAtLeast(16)
}
