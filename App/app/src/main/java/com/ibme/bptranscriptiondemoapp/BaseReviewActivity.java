package com.ibme.bptranscriptiondemoapp;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.ibme.bptranscriptiondemoapp.utils.Constants;
import com.ibme.bptranscriptiondemoapp.utils.Utils;

/**
 * Abstract base for review screens. Displays the captured (and SMART-BP annotated)
 * image alongside the transcribed DBP / SBP / HR values. Subclasses supply
 * the Bitmap via {@link #setPhoto()} and define where "Continue" leads via
 * {@link #nextScreen()}.
 */
public abstract class BaseReviewActivity extends BaseActivity {
    private Button continueBtn;
    private ImageView mPicture;
    protected Bitmap mPhoto;
    protected String bpImageFrame = "";

    /** Returns the Bitmap to display (rotation-corrected by the subclass). */
    protected abstract Bitmap setPhoto();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i(Constants.NAV_TAG, this.getClass().getSimpleName());

        bpImageFrame = getIntent().getStringExtra(Constants.EXTRA_BP_IMAGE_FRAME);

        Utils.getScreenDimensions(this);
        setContentView(R.layout.review);

        mPhoto = setPhoto();

        initializeViews();
        initializeListeners();
        initializePicture();
        initializeResult();
    }

    public void initializeViews() {
        continueBtn = findViewById(R.id.continue_btn);
        mPicture = findViewById(R.id.patient_pic);
        findViewById(R.id.reviewInfo).setVisibility(View.VISIBLE);

        Utils.setButtonSize(continueBtn);
    }

    public void initializeListeners() {
        continueBtn.setOnClickListener(v -> nextScreen());
    }

    public void initializePicture() {
        mPicture.setImageBitmap(mPhoto);
    }

    /** Populates the DBP / SBP / HR TextViews from the shared result fields. */
    @SuppressLint("SetTextI18n")
    public void initializeResult() {
        TextView sbpText = findViewById(R.id.sbp);
        sbpText.setVisibility(View.VISIBLE);
        if (yolo_sbp == -1) {
            sbpText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            sbpText.setText("SBP - Number could not be detected");
        } else {
            sbpText.setText("SBP - " + yolo_sbp);
        }

        TextView dbpText = findViewById(R.id.dbp);
        dbpText.setVisibility(View.VISIBLE);
        if (yolo_dbp == -1) {
            dbpText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            dbpText.setText("DBP - Number could not be detected");
        } else {
            dbpText.setText("DBP - " + yolo_dbp);
        }

        TextView hrText = findViewById(R.id.hr);
        hrText.setVisibility(View.VISIBLE);
        if (yolo_pulse == -1) {
            hrText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            hrText.setText("HR - Number could not be detected");
        } else {
            hrText.setText("HR - " + yolo_pulse);
        }
    }

    /** Back navigation is disabled on the review screen. */
    @Override
    public void onBackPressed() {
        // intentionally suppressed
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onDestroy() {
        if (mPhoto != null) {
            mPhoto.recycle();
            mPhoto = null;
        }
        super.onDestroy();
    }
}
