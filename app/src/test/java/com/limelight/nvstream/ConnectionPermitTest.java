package com.limelight.nvstream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class ConnectionPermitTest {
    private final Semaphore shared = new Semaphore(1);

    @Test
    public void closingBeforeTheLockIsTakenNeverStartsAndNeverReleases() throws Exception {
        ConnectionPermit permit = new ConnectionPermit(shared);
        assertFalse("nothing native to stop", permit.cancel());
        permit.release();
        assertFalse(permit.acquire());
        assertEquals("no extra permits handed out", 1, shared.availablePermits());
    }

    @Test
    public void closingWhileWaitingForAnotherConnectionGivesTheLockStraightBack() throws Exception {
        ConnectionPermit first = new ConnectionPermit(shared);
        ConnectionPermit second = new ConnectionPermit(shared);
        assertTrue(first.acquire());

        AtomicBoolean started = new AtomicBoolean(true);
        CountDownLatch done = new CountDownLatch(1);
        Thread waiting = new Thread(() -> {
            try {
                started.set(second.acquire());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            done.countDown();
        });
        waiting.start();
        while (!shared.hasQueuedThreads()) {
            Thread.yield();
        }
        assertFalse(second.cancel());
        first.release();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertFalse(started.get());
        assertEquals(1, shared.availablePermits());
    }

    @Test
    public void closingWhileConnectingReleasesOnceEvenIfTheConnectionAlsoFails() throws Exception {
        ConnectionPermit permit = new ConnectionPermit(shared);
        assertTrue(permit.acquire());
        assertTrue("native code must be stopped", permit.cancel());
        permit.release(); // startConnection() failed
        permit.release(); // stop() finished
        assertEquals(1, shared.availablePermits());
    }

    @Test
    public void repeatedStopsDoNotLetTwoConnectionsRunAtOnce() throws Exception {
        ConnectionPermit first = new ConnectionPermit(shared);
        assertTrue(first.acquire());
        first.cancel(); first.release();
        first.cancel(); first.release();

        ConnectionPermit second = new ConnectionPermit(shared);
        assertTrue(second.acquire());
        assertEquals(0, shared.availablePermits());
    }
}
