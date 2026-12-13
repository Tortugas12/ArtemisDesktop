package com.limelight.binding.video;

public interface PerfOverlayListener {
    void onPerfUpdate(final String text);
    default void onStructuredPerfUpdate(float fps, float decodeLatencyMs, int width, int height) {}
}
