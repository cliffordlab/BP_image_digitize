package com.ibme.bptranscriptiondemoapp;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

/**
 * Application class. Starts the Chaquopy Python runtime on first launch and
 * keeps the loaded SMART-BP module alive for the process lifetime so every camera
 * activity can reuse the same interpreter without reloading from disk.
 */
public class BpTranscriptionDemoApp extends Application {
    private static final String TAG = "BpTranscriptionDemoApp";

    private static Context context;
    private PyObject yoloModelObject;

    @Override
    public void onCreate() {
        super.onCreate();
        context = getApplicationContext();

        if (!Python.isStarted()) {
            Python.start(new AndroidPlatform(context));
        }
        // Load the Python inference module once; subsequent calls use the cached object.
        yoloModelObject = Python.getInstance().getModule("SMART-BP_tflite");
        Log.i(TAG, "Python runtime started and SMART-BP module loaded");
    }

    /** Returns the singleton SMART-BP module object for use in camera activities. */
    public PyObject getYoloModelObject() {
        return yoloModelObject;
    }
}
