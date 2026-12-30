package com.limelight.nvstream;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UnfinishedLaunchTest {
    private final UnfinishedLaunch launch = new UnfinishedLaunch();

    @Test
    public void nextLaunchWaitsUntilThePcGivesUpOnTheUnfinishedOne() {
        launch.onAccepted("pc-a", 1000);
        assertEquals(UnfinishedLaunch.HOST_WAIT_MS - 4000, launch.remainingMs("pc-a", 5000));
        assertEquals(0, launch.remainingMs("pc-a", 1000 + UnfinishedLaunch.HOST_WAIT_MS));
    }

    @Test
    public void completedConnectionsAndOtherPcsNeverWait() {
        launch.onAccepted("pc-a", 1000);
        assertEquals(0, launch.remainingMs("pc-b", 1500));
        launch.onConnected();
        assertEquals(0, launch.remainingMs("pc-a", 1500));
    }
}
