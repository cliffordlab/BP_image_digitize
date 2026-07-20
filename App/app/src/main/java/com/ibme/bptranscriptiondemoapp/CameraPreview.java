package com.ibme.bptranscriptiondemoapp;

import java.io.IOException;

import android.content.Context;
import android.content.res.Configuration;
import android.hardware.Camera;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

/**
 * SurfaceView that hosts the camera preview. Connects/disconnects the Camera
 * hardware as the surface is created, changed, and destroyed.
 */
public class CameraPreview extends SurfaceView implements SurfaceHolder.Callback {
    private static final String TAG = "CameraPreview";
    private final SurfaceHolder sh;
    private final Camera camera;

    public CameraPreview(Context context, Camera cm) {
        super(context);
        camera = cm;
        sh = getHolder();
        sh.addCallback(this);
        // Deprecated constant required for API < 11.
        sh.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        if (camera == null) {
            Log.e(TAG, "surfaceCreated: camera is null, skipping preview setup");
            return;
        }
        try {
            camera.setPreviewDisplay(holder);
            camera.startPreview();
        } catch (IOException e) {
            Log.e(TAG, "Error setting up preview: " + e.getMessage());
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (camera == null || sh.getSurface() == null) return;

        try {
            camera.stopPreview();
        } catch (Exception e) {
            // Preview wasn't running — safe to ignore.
        }

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            camera.setDisplayOrientation(90);
        }

        try {
            camera.setPreviewDisplay(sh);
            camera.startPreview();
        } catch (Exception e) {
            Log.e(TAG, "Error restarting preview: " + e.getMessage());
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        // Camera release is handled by the owning Activity in onPause().
    }
}
