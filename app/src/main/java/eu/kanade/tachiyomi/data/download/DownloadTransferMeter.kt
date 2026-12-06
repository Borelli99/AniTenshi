package eu.kanade.tachiyomi.data.download

import android.os.SystemClock

/**
 * AniTenshi: how a download is going, for the speed and the time left shown in the download queue and in the
 * notification.
 *
 * @param bytes what has been downloaded so far.
 * @param totalBytes about how much it will have downloaded when done, null when that can't be told (yet).
 * @param bytesPerSecond the speed over the last seconds, null until it can be trusted or while nothing arrives.
 * @param secondsLeft null until it can be trusted, while nothing arrives, or when the length of what is downloaded
 *   isn't known.
 */
data class DownloadTransfer(
    val bytes: Long,
    val totalBytes: Long?,
    val bytesPerSecond: Long?,
    val secondsLeft: Long?,
)

/**
 * AniTenshi: measures a download (or a whole queue) for [DownloadTransfer].
 *
 * The speed is the average over the last [SPEED_WINDOW_MILLIS], so it doesn't jump with every packet. The time left
 * comes from how fast the download gets through its length (the seconds of an episode's video) over the last
 * [TIME_WINDOW_MILLIS]: an episode's size is only known once it's done, while its length is known from the start.
 *
 * Nothing is told before it can be trusted: the speed after [SPEED_MIN_MILLIS], the time left and the final size
 * after [TIME_MIN_MILLIS] and 1% of the length, and neither the speed nor the time left once nothing has arrived for
 * [STALL_MILLIS] (the network went away, the source stalls).
 *
 * Thread-safe: the downloader feeds it while the queue screen and the notification read it.
 */
class DownloadTransferMeter {

    private class Sample(val time: Long, val bytes: Long, val position: Double)

    // At most one every SAMPLE_INTERVAL_MILLIS, oldest first, back to TIME_WINDOW_MILLIS ago
    private val samples = ArrayDeque<Sample>()

    private var length: Double? = null
    private var bytes = 0L
    private var position = 0.0
    private var startTime = NOT_STARTED
    private var lastArrival = NOT_STARTED

    /**
     * Starts over, for a new download or a new attempt at one (which starts from nothing again).
     *
     * @param length the length of what is downloaded, in the unit of [updatePosition], or null when unknown.
     */
    @Synchronized
    fun reset(length: Double? = null) {
        samples.clear()
        this.length = length?.takeIf { it > 0 }
        bytes = 0
        position = 0.0
        startTime = NOT_STARTED
        lastArrival = NOT_STARTED
    }

    /** [count] more bytes arrived. */
    @Synchronized
    fun addBytes(count: Long, now: Long = SystemClock.elapsedRealtime()) {
        if (count <= 0) return
        begin(now)
        bytes += count
        lastArrival = now
        record(now)
    }

    /** The download got to [position] of its length. */
    @Synchronized
    fun updatePosition(position: Double, now: Long = SystemClock.elapsedRealtime()) {
        if (position <= this.position) return
        begin(now)
        this.position = position
        lastArrival = now
        record(now)
    }

    /** How the download is going, or null until something arrived. */
    @Synchronized
    fun snapshot(now: Long = SystemClock.elapsedRealtime()): DownloadTransfer? {
        if (startTime == NOT_STARTED) return null
        val running = now - startTime
        val stalled = now - lastArrival > STALL_MILLIS

        val bytesPerSecond = if (running >= SPEED_MIN_MILLIS && !stalled) {
            val base = baseSample(now, SPEED_WINDOW_MILLIS)
            val span = now - base.time
            if (span > 0) (bytes - base.bytes) * 1000 / span else null
        } else {
            null
        }

        val length = length
        val fraction = if (length != null) (position / length).coerceAtMost(1.0) else 0.0
        val trusted = length != null && running >= TIME_MIN_MILLIS && fraction >= MIN_FRACTION

        val totalBytes = if (trusted) (bytes / fraction).toLong().coerceAtLeast(bytes) else null

        val secondsLeft = if (trusted && !stalled) {
            val base = baseSample(now, TIME_WINDOW_MILLIS)
            val span = now - base.time
            val perSecond = if (span > 0) (position - base.position) * 1000 / span else 0.0
            if (perSecond > 0) ((length - position).coerceAtLeast(0.0) / perSecond).toLong() else null
        } else {
            null
        }

        return DownloadTransfer(
            bytes = bytes,
            totalBytes = totalBytes,
            bytesPerSecond = bytesPerSecond,
            secondsLeft = secondsLeft,
        )
    }

    private fun begin(now: Long) {
        if (startTime != NOT_STARTED) return
        startTime = now
        // The point the averages start from: nothing yet
        samples.addLast(Sample(now, bytes, position))
    }

    private fun record(now: Long) {
        if (now - samples.last().time >= SAMPLE_INTERVAL_MILLIS) {
            samples.addLast(Sample(now, bytes, position))
        }
        // Keeps the newest sample that is at least the longest window old, for averages over the whole window
        while (samples.size > 1 && samples[1].time <= now - TIME_WINDOW_MILLIS) {
            samples.removeFirst()
        }
    }

    /** The newest sample at least [window] old, or the oldest one while the download is younger than that. */
    private fun baseSample(now: Long, window: Long): Sample {
        return samples.lastOrNull { it.time <= now - window } ?: samples.first()
    }

    companion object {
        private const val NOT_STARTED = -1L

        const val SPEED_WINDOW_MILLIS = 10_000L
        const val TIME_WINDOW_MILLIS = 30_000L
        const val SPEED_MIN_MILLIS = 3_000L
        const val TIME_MIN_MILLIS = 10_000L
        const val STALL_MILLIS = 5_000L
        private const val SAMPLE_INTERVAL_MILLIS = 250L

        // Before this much of the length, the time left and the final size are mostly guesswork
        private const val MIN_FRACTION = 0.01
    }
}
