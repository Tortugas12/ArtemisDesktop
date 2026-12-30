package com.limelight.nvstream;

import java.util.concurrent.Semaphore;

/**
 * One connection's claim on the process-wide "only one native connection at a time" lock.
 *
 * A connection can be cancelled at any point: before it holds the lock, while it is waiting for it,
 * while it is connecting, or after it is up. Whatever the order, a cancelled connection never
 * starts and the shared lock is given back exactly once.
 */
final class ConnectionPermit {
    private final Semaphore shared;
    private boolean cancelled;
    private boolean held;

    ConnectionPermit(Semaphore shared) {
        this.shared = shared;
    }

    /** Blocks until the lock is free. Returns false, holding nothing, if the connection was cancelled. */
    boolean acquire() throws InterruptedException {
        if (isCancelled()) {
            return false;
        }
        shared.acquire();
        synchronized (this) {
            if (cancelled) {
                shared.release();
                return false;
            }
            held = true;
            return true;
        }
    }

    /** Marks the connection as cancelled. Returns true if it holds the lock, so native code must be stopped. */
    synchronized boolean cancel() {
        cancelled = true;
        return held;
    }

    synchronized boolean isCancelled() {
        return cancelled;
    }

    synchronized boolean isHeld() {
        return held;
    }

    /** Gives the lock back. Safe to call more than once. */
    synchronized void release() {
        if (held) {
            held = false;
            shared.release();
        }
    }
}
