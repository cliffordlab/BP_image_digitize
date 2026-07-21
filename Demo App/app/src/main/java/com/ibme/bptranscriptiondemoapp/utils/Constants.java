package com.ibme.bptranscriptiondemoapp.utils;

/**
 * Application-wide constants.
 */
public class Constants {
    // Logcat tag used for activity-navigation.
    public static final String NAV_TAG = "Nav";

    // App identity shown in the camera intro header.
    public static final String APP_NAME    = "SMART-BP";

    // Intent extra keys passed between activities.
    public static final String EXTRA_BP_IMAGE_FRAME = "bp_image_frame";
    public static final String EXTRA_BP_IMAGE_PATH  = "bp_image_path";
    public static final String EXTRA_RETAKE_COUNT   = "retake_count";

    // File naming.
    public static final String IMAGE_PREFIX       = "original_bp_image_";
    public static final String TRANSCRIBED_PREFIX = "transcribed_bp_image_";
    public static final String CSV_FILENAME       = "bp_transcription.csv";

    // Maximum number of automatic retake prompts before moving on.
    public static final int MAX_RETAKES = 3;

    // Root folder name under Documents/ where captured images and CSV logs are saved.
    public static final String ROOT_NAME = "SMART-BP_demo_app";
}
