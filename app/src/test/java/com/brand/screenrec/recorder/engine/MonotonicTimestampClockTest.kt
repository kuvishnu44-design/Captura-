package com.brand.screenrec.recorder.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeNanoTimeSource(var currentNs: Long = 1_000_000_000L) : NanoTimeSource {
    override fun nanoTime(): Long = currentNs
    fun advanceMs(ms: Long) {
        currentNs += ms * 1_000_000L
    }
}

class MonotonicTimestampClockTest {

    @Test
    fun `pause drops frames and offsets resume timestamps with zero gap`() {
        val timeSource = FakeNanoTimeSource()
        val clock = MonotonicTimestampClock(timeSource)

        clock.start()
        val frame1 = clock.mapVideoPtsUs(10_000_000L)
        assertEquals(0L, frame1)

        timeSource.advanceMs(33L)
        val frame2 = clock.mapVideoPtsUs(10_033_000L)
        assertEquals(33_000L, frame2)

        // Pause for 5 full seconds
        clock.pause()
        assertTrue(clock.isPaused)
        timeSource.advanceMs(2_000L)
        assertNull(clock.mapVideoPtsUs(12_033_000L))
        assertNull(clock.nextAudioPtsUs(1024, 48_000))

        timeSource.advanceMs(3_000L)
        clock.resume()
        assertFalsePaused(clock)

        // Active elapsed time should still be ~33ms, NOT 5033ms
        assertEquals(33L, clock.elapsedActiveMs())

        timeSource.advanceMs(17L)
        val frameAfterResume = clock.mapVideoPtsUs(15_050_000L)!!
        assertEquals(50_000L, frameAfterResume)
        assertTrue(frameAfterResume > frame2!!)
    }

    @Test
    fun `audio pts advances monotonically and stays synced across pause`() {
        val timeSource = FakeNanoTimeSource()
        val clock = MonotonicTimestampClock(timeSource)
        clock.start()

        val pts1 = clock.nextAudioPtsUs(sampleCount = 1024, sampleRateHz = 48_000)!!
        assertEquals(0L, pts1)

        timeSource.advanceMs(21L)
        val pts2 = clock.nextAudioPtsUs(sampleCount = 1024, sampleRateHz = 48_000)!!
        assertEquals(21_333L, pts2)

        clock.pause()
        timeSource.advanceMs(10_000L)
        clock.resume()

        timeSource.advanceMs(21L)
        val pts3 = clock.nextAudioPtsUs(sampleCount = 1024, sampleRateHz = 48_000)!!
        assertEquals(42_666L, pts3)
        assertTrue(pts3 > pts2)
        assertTrue(pts3 < 100_000L)
    }

    @Test
    fun `video and audio output timestamps offset to zero and stay strictly monotonic`() {
        val clock = MonotonicTimestampClock(FakeNanoTimeSource())
        clock.start()

        // First video frame starts at 0 regardless of hardware clock offset
        assertEquals(0L, clock.mapVideoPtsUs(987_654_321L))
        assertEquals(16_667L, clock.mapVideoPtsUs(987_670_988L))
        // Non-monotonic hardware PTS is clamped strictly above last output PTS
        assertEquals(16_668L, clock.mapVideoPtsUs(987_660_000L))

        // Track 0 and Track 1 audio outputs independently start at 0 us
        assertEquals(0L, clock.mapAudioOutputPtsUs(0, 500_000L))
        assertEquals(21_333L, clock.mapAudioOutputPtsUs(0, 521_333L))
        assertEquals(21_334L, clock.mapAudioOutputPtsUs(0, 520_000L))

        assertEquals(0L, clock.mapAudioOutputPtsUs(1, 750_000L))
        assertEquals(23_219L, clock.mapAudioOutputPtsUs(1, 773_219L))
    }

    private fun assertFalsePaused(clock: MonotonicTimestampClock) {
        assertEquals(false, clock.isPaused)
    }
}
