package com.limelight.binding.video;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DecoderStallDetectorTest {
    private static final long MS = 1_000_000L;
    private final DecoderStallDetector detector = new DecoderStallDetector();

    private void feed(long fromMs, long toMs) {
        for (long t = fromMs; t <= toMs; t += 16) {
            detector.onInput(t * MS);
        }
    }

    @Test
    public void quietNetworkIsNotAStall() {
        feed(0, 1000);
        detector.onOutput();
        detector.onInput(1016 * MS); // the last frame before the gap is still in the decoder
        for (long t = 1016; t < 20_000; t += 50) {
            assertFalse("at " + t, detector.checkStalled(t * MS));
        }
    }

    @Test
    public void firstFramesAfterAGapGetTimeToDecode() {
        feed(0, 1000);
        detector.onOutput();
        detector.onInput(1016 * MS);
        detector.onInput(4000 * MS);
        assertFalse(detector.checkStalled(4010 * MS));
        detector.onOutput();
        assertFalse(detector.checkStalled(4020 * MS));
    }

    @Test
    public void framesInButNoneOutIsAStallAndFiresOncePerPeriod() {
        detector.onInput(0);
        detector.onOutput();
        feed(16, 1300);
        assertTrue(detector.checkStalled(1300 * MS));
        assertFalse(detector.checkStalled(1310 * MS));
    }

    @Test
    public void decoderThatStopsTakingInputIsAStall() {
        feed(0, 300);
        detector.onOutput();
        // The network thread is stuck waiting for a free buffer and reports that every 10 ms
        for (long t = 310; t <= 1520; t += 10) detector.onInput(t * MS);
        assertTrue(detector.checkStalled(1520 * MS));
    }

    @Test
    public void slowStartIsNotAStall() {
        feed(0, 5000);
        assertFalse(detector.checkStalled(5000 * MS));
    }
}
