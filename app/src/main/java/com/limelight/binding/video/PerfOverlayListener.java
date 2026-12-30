package com.limelight.binding.video;

public interface PerfOverlayListener {
    void onPerfUpdate(final String text);

    /** Sent about once a second while video arrives, whether or not the text overlay is on. */
    default void onStreamStats(float fps, float decodeTimeMs, String codec) {}
}
