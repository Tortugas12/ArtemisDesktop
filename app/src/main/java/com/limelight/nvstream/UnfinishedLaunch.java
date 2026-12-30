package com.limelight.nvstream;

/**
 * Remembers a launch the PC accepted but whose connection never completed. The PC keeps waiting for that
 * connection for ten seconds and turns away any newer one until then, so the next attempt has to wait too.
 */
final class UnfinishedLaunch {
    static final long HOST_WAIT_MS = 10_500;

    private String host;
    private long expiresAtMs;

    synchronized void onAccepted(String host, long nowMs) {
        this.host = host;
        expiresAtMs = nowMs + HOST_WAIT_MS;
    }

    synchronized void onConnected() {
        host = null;
    }

    /** How long a new launch on this PC should still wait. 0 means go ahead. */
    synchronized long remainingMs(String host, long nowMs) {
        return host.equals(this.host) ? Math.max(0, expiresAtMs - nowMs) : 0;
    }
}
