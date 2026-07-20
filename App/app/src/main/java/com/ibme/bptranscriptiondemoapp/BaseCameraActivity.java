package com.ibme.bptranscriptiondemoapp;

import android.Manifest;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.hardware.Camera.PictureCallback;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.ViewGroup.MarginLayoutParams;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.chaquo.python.PyObject;
import com.ibme.bptranscriptiondemoapp.utils.Constants;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Abstract base for camera-capture screens. Handles camera lifecycle (open/close,
 * permission requests, preview setup) and SMART-BP inference after a photo is taken.
 *
 * Subclasses implement:
 *   - {@link #getPhoto()} – destination File for the captured JPEG.
 *   - {@link #setOverlay(ImageView)} – optional framing overlay drawn over the preview.
 *   - {@link #nextScreen()} – where to navigate after a successful capture.
 */
public abstract class BaseCameraActivity extends BaseActivity {
    private static final int REQUEST_CAMERA_PERMISSION = 201;
    private static final String TAG = "BaseCameraActivity";

    private Camera camera;
    private CameraPreview preview;
    private File mPhoto;
    protected String bpImageFrame = "";
    private int retakeCount = 0;

    protected abstract File getPhoto();
    protected abstract void setOverlay(ImageView overlay);

    static PyObject yoloModelObject;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i(Constants.NAV_TAG, this.getClass().getSimpleName());

        bpImageFrame = getIntent().getStringExtra(Constants.EXTRA_BP_IMAGE_FRAME);
        retakeCount = getIntent().getIntExtra(Constants.EXTRA_RETAKE_COUNT, 0);

        BpTranscriptionDemoApp app = (BpTranscriptionDemoApp) getApplicationContext();
        yoloModelObject = app.getYoloModelObject();

        mPhoto = getPhoto();

        if (!checkCameraExists(this)) {
            finish();
            return;
        }
        if (!hasCameraPermission()) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA},
                    REQUEST_CAMERA_PERMISSION);
            return;
        }
        openCameraAndSetup();
    }

    private boolean checkCameraExists(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA);
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void openCameraAndSetup() {
        camera = getCameraInstance();
        if (camera == null) {
            Log.e(TAG, "Camera unavailable — aborting camera activity");
            finish();
            return;
        }
        setUpLayout();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCameraAndSetup();
            } else {
                Log.e(TAG, "Camera permission denied — aborting camera activity");
                finish();
            }
        }
    }

    private Camera getCameraInstance() {
        Camera cam = null;
        try {
            cam = Camera.open();
            Camera.Parameters params = cam.getParameters();
            List<Camera.Size> sizes = params.getSupportedPictureSizes();
            Camera.Size size = sizes.get(1);
            params.setPictureSize(size.width, size.height);
            params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            params.setRotation(90);
            cam.setParameters(params);
        } catch (Exception e) {
            Log.e(TAG, "Failed to open camera: " + e.getMessage());
            if (cam != null) {
                cam.release();
                cam = null;
            }
        }
        return cam;
    }

    private void getImage() {
        PictureCallback picture = (data, cam) -> {
            if (camera != null) {
                camera.stopPreview();
                camera.release();
                camera = null;
            }
            new SaveImageTask().execute(data);
        };

        try {
            if (camera != null) {
                camera.takePicture(null, null, picture);
            } else {
                Log.e(TAG, "Camera object is null");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error taking picture: " + e.getMessage());
        }
    }

    private void setUpLayout() {
        setContentView(R.layout.camera);
        preview = new CameraPreview(this, camera);
        FrameLayout frame = findViewById(R.id.camera_preview);
        frame.addView(preview);

        ImageView pOverlay = findViewById(R.id.overlay);
        setOverlay(pOverlay);
        pOverlay.bringToFront();
        MarginLayoutParams bp = (MarginLayoutParams) pOverlay.getLayoutParams();
        bp.bottomMargin = 180;
        pOverlay.setLayoutParams(bp);

        Button captureButton = findViewById(R.id.camera_button);
        captureButton.bringToFront();
        MarginLayoutParams mp = (MarginLayoutParams) captureButton.getLayoutParams();
        mp.topMargin = 310;
        captureButton.setLayoutParams(mp);
        captureButton.setOnClickListener(v -> getImage());
    }

    /**
     * Background task that writes the raw JPEG bytes from the camera callback to
     * disk, then triggers SMART-BP inference and moves to the next screen.
     */
    class SaveImageTask extends AsyncTask<byte[], String, String> {
        @Override
        protected String doInBackground(byte[]... data) {
            mPhoto = getPhoto();
            if (mPhoto == null) {
                Log.e(TAG, "Error creating media file; check storage permissions");
                return null;
            }

            try {
                FileOutputStream fos = new FileOutputStream(mPhoto);
                fos.write(data[0]);
                fos.close();
                Log.i(TAG, "Saved image: " + mPhoto.getPath());
            } catch (FileNotFoundException e) {
                Log.e(TAG, "File not found: " + e.getMessage());
            } catch (IOException e) {
                Log.e(TAG, "I/O error writing image: " + e.getMessage());
            }
            return null;
        }

        @Override
        protected void onPostExecute(String result) {
            runYoloModel();
        }
    }

    /**
     * Runs SMART-BP inference on {@link #mPhoto} in a background thread, updates
     * the shared BP result fields, logs results to CSV, and navigates to the
     * next screen or prompts a retake if the values are invalid.
     */
    private void runYoloModel() {
        yolo_sbp = -1;
        yolo_dbp = -1;
        yolo_pulse = -1;

        ProgressDialog progressDialog = new ProgressDialog(this);
        progressDialog.setMessage("Processing...");
        progressDialog.setCancelable(false);
        progressDialog.show();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Handler handler = new Handler(Looper.getMainLooper());

        executor.execute(() -> {
            // Derive the annotated-image save path alongside the original.
            Path savePath = Paths.get(mPhoto.getPath());
            String fileName = savePath.getFileName().toString();
            int dotIndex = fileName.lastIndexOf('.');
            String stem = (dotIndex == -1) ? fileName : fileName.substring(0, dotIndex);
            String suffix = (dotIndex == -1) ? "" : fileName.substring(dotIndex);
            String transcribedStem = stem.startsWith(Constants.IMAGE_PREFIX)
                    ? Constants.TRANSCRIBED_PREFIX + stem.substring(Constants.IMAGE_PREFIX.length())
                    : Constants.TRANSCRIBED_PREFIX + stem;
            Path imageSavePath = savePath.resolveSibling(transcribedStem + suffix);

            PyObject runYoloModelFunc = yoloModelObject.get("run_yolo");
            PyObject YoloResult = runYoloModelFunc.call(mPhoto.getPath(), imageSavePath, 1);
            int[] yoloResult = (YoloResult != null) ? YoloResult.toJava(int[].class) : null;

            handler.post(() -> {
                if (progressDialog.isShowing()) {
                    progressDialog.dismiss();
                }

                if (YoloResult != null) {
                    int sbpVal   = yoloResult.length > 0 ? yoloResult[0] : -1;
                    int dbpVal   = yoloResult.length > 1 ? yoloResult[1] : -1;
                    int pulseVal = yoloResult.length > 2 ? yoloResult[2] : -1;
                    Log.i(TAG, "SMART-BP result: sbp=" + sbpVal + " dbp=" + dbpVal + " hr=" + pulseVal);

                    yolo_sbp   = sbpVal;
                    yolo_dbp   = dbpVal;
                    yolo_pulse = pulseVal;

                    // Append this reading to the session CSV log.
                    File csvFile = new File(mPhoto.getParent(), Constants.CSV_FILENAME);
                    String[] parts = mPhoto.getName().split("_");
                    String tsWithExt = parts[parts.length - 1];
                    int dot = tsWithExt.lastIndexOf('.');
                    String timeStampMs = (dot > 0) ? tsWithExt.substring(0, dot) : "";
                    try {
                        appendRowToCsv(
                                new String[]{
                                        timeStampMs,
                                        sbpVal   == -1 ? "NaN" : String.valueOf(sbpVal),
                                        dbpVal   == -1 ? "NaN" : String.valueOf(dbpVal),
                                        pulseVal == -1 ? "NaN" : String.valueOf(pulseVal),
                                        mPhoto.getName()},
                                csvFile);
                    } catch (IOException e) {
                        Log.e(TAG, "CSV write error: " + e.getMessage());
                    }

                    if ((yolo_sbp == -1 || yolo_dbp == -1 || yolo_pulse == -1)) {
                        if (retakeCount >= Constants.MAX_RETAKES) {
                            nextScreen();
                        } else {
                            retakeCount++;
                            showRetakeDialog(this::restartActivity);
                        }
                    } else {
                        nextScreen();
                    }
                }
            });
        });
    }

    /** Appends a data row to the session CSV, creating the file with a header if needed. */
    private void appendRowToCsv(String[] row, File file) throws IOException {
        if (!file.exists()) {
            FileWriter fw = new FileWriter(file, false);
            BufferedWriter bw = new BufferedWriter(fw);
            bw.write("timestamp_ms,sbp,dbp,hr,file_name");
            bw.newLine();
            bw.write(String.join(",", row));
            bw.newLine();
            bw.close();
        } else {
            FileWriter fw = new FileWriter(file, true);
            BufferedWriter bw = new BufferedWriter(fw);
            bw.write(String.join(",", row));
            bw.newLine();
            bw.close();
        }
    }

    /** Restarts this activity (used to reset the camera after a failed capture). */
    private void restartActivity() {
        Intent intent = getIntent();
        intent.putExtra(Constants.EXTRA_RETAKE_COUNT, retakeCount);
        finish();
        startActivity(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!hasCameraPermission()) return;

        if (camera == null) {
            camera = getCameraInstance();
            if (camera != null) {
                setUpLayout();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (camera != null) {
            camera.stopPreview();
            camera.release();
            camera = null;
        }
    }
}
