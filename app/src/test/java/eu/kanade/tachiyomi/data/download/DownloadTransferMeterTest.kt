package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.longs.shouldBeInRange
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DownloadTransferMeterTest {

    /** Feeds [meter] 1 MB/s and 4 s of video per second, every 250 ms, from [from] to [to] (ms). */
    private fun feed(meter: DownloadTransferMeter, from: Long, to: Long, position: (Long) -> Double) {
        var time = from
        while (time <= to) {
            meter.addBytes(250_000, time)
            meter.updatePosition(position(time), time)
            time += 250
        }
    }

    @Test
    fun `nothing before anything arrives`() {
        val meter = DownloadTransferMeter()
        meter.reset(length = 1440.0)
        meter.snapshot(now = 5_000).shouldBeNull()
    }

    @Test
    fun `speed only after a few seconds, time left only after ten`() {
        val meter = DownloadTransferMeter()
        meter.reset(length = 1440.0)
        feed(meter, 0, 2_000) { it / 250.0 }

        val early = meter.snapshot(now = 2_000).shouldNotBeNull()
        early.bytesPerSecond.shouldBeNull()
        early.secondsLeft.shouldBeNull()
        early.totalBytes.shouldBeNull()

        feed(meter, 2_250, 5_000) { it / 250.0 }
        val speedOnly = meter.snapshot(now = 5_000).shouldNotBeNull()
        speedOnly.bytesPerSecond.shouldNotBeNull().shouldBeInRange(950_000L..1_100_000L)
        speedOnly.secondsLeft.shouldBeNull()

        feed(meter, 5_250, 40_000) { it / 250.0 }
        val all = meter.snapshot(now = 40_000).shouldNotBeNull()
        all.bytesPerSecond.shouldNotBeNull().shouldBeInRange(950_000L..1_050_000L)
        // 160 s of 1440 done at 4 s a second: 320 s left
        all.secondsLeft.shouldNotBeNull().shouldBeInRange(310L..330L)
        // 40 MB for 160 s of 1440: about 360 MB
        all.totalBytes.shouldNotBeNull().shouldBeInRange(355_000_000L..365_000_000L)
    }

    @Test
    fun `speed and time left go away when nothing arrives`() {
        val meter = DownloadTransferMeter()
        meter.reset(length = 1440.0)
        feed(meter, 0, 20_000) { it / 250.0 }
        meter.snapshot(now = 24_000).shouldNotBeNull().bytesPerSecond.shouldNotBeNull()

        val stalled = meter.snapshot(now = 26_000).shouldNotBeNull()
        stalled.bytesPerSecond.shouldBeNull()
        stalled.secondsLeft.shouldBeNull()
        // What it got and about how much it will be stay true
        stalled.bytes shouldBe meter.snapshot(now = 20_000)!!.bytes
        stalled.totalBytes.shouldNotBeNull()
    }

    @Test
    fun `no time left nor total when the length is unknown`() {
        val meter = DownloadTransferMeter()
        meter.reset(length = null)
        feed(meter, 0, 20_000) { it / 250.0 }
        val transfer = meter.snapshot(now = 20_000).shouldNotBeNull()
        transfer.bytesPerSecond.shouldNotBeNull()
        transfer.secondsLeft.shouldBeNull()
        transfer.totalBytes.shouldBeNull()
    }

    @Test
    fun `speed follows the last seconds`() {
        val meter = DownloadTransferMeter()
        feed(meter, 0, 20_000) { 0.0 }
        // Then 4 MB/s
        var time = 20_250L
        while (time <= 40_000) {
            meter.addBytes(1_000_000, time)
            time += 250
        }
        meter.snapshot(now = 40_000).shouldNotBeNull().bytesPerSecond
            .shouldNotBeNull().shouldBeInRange(3_900_000L..4_100_000L)
    }

    @Test
    fun `reset starts over`() {
        val meter = DownloadTransferMeter()
        feed(meter, 0, 20_000) { it / 250.0 }
        meter.reset(length = 1440.0)
        meter.snapshot(now = 20_500).shouldBeNull()
    }
}
