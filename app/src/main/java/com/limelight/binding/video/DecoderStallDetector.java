package com.limelight.binding.video;

/**
 * Tells a decoder that has stopped producing frames apart from a network that has stopped
 * delivering them. Only the first is worth flushing the decoder for.
 *
 * Input is reported by the network thread, output by the render thread. A decoder that no longer
 * accepts input counts as having input, because it is sitting on frames it has not shown.
 */
final class DecoderStallDetector {
    static final long STALL_NS = 1_200_000_000L;
    static final long INPUT_GAP_NS = 500_000_000L;

    private boolean sawOutput;
    private boolean waiting;
    private long waitingSinceNs;
    private long lastInputNs;

    synchronized void onInput(long nowNs) {
        // After a gap in the stream the decoder gets a fresh allowance to catch up
        if (!waiting || nowNs - lastInputNs > INPUT_GAP_NS) {
            waiting = true;
            waitingSinceNs = nowNs;
        }
        lastInputNs = nowNs;
    }

    synchronized void onOutput() {
        sawOutput = true;
        waiting = false;
    }

    /** True when frames keep going in but none have come out for a while. Restarts the clock when it fires. */
    synchronized boolean checkStalled(long nowNs) {
        if (!sawOutput || !waiting || nowNs - lastInputNs > INPUT_GAP_NS || nowNs - waitingSinceNs <= STALL_NS) {
            return false;
        }
        waitingSinceNs = nowNs;
        return true;
    }
}
