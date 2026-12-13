package com.limelight.utils;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.Surface;

import com.limelight.preferences.PreferenceConfiguration;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class Stereo3DRenderer implements GLSurfaceView.Renderer {

    public interface OnSurfaceReadyListener {
        void onStereo3DSurfaceReady(Surface surface);
    }

    public static volatile boolean isActive = false;
    public static volatile boolean isMovieMode = false;
    public static volatile float threeDFps = 0f;
    public static volatile String renderer = "None";
    public static volatile float drawDelay = 0.0f;

    public Stereo3DRenderer(
            GLSurfaceView glSurfaceView,
            OnSurfaceReadyListener listener,
            Context context,
            PreferenceConfiguration prefConfig
    ) {
        // No-op stub: mobile XR 2D-to-3D MiDaS renderer is removed in Artemis Desktop.
    }

    public void onSurfaceDestroyed() {}

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {}

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {}

    @Override
    public void onDrawFrame(GL10 gl) {}
}
