package com.ibme.bptranscriptiondemoapp;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Bundle;

import com.ibme.bptranscriptiondemoapp.utils.Constants;
import com.ibme.bptranscriptiondemoapp.utils.Utils;

import java.io.File;
import java.io.IOException;

/**
 * Review screen. Displays the SMART-BP annotated image with the transcribed BP
 * values. "Continue" navigates back to {@link CameraIntro} for another reading.
 */
public class Review extends BaseReviewActivity {
    @Override
    protected Bitmap setPhoto() {
        Bundle extras = getIntent().getExtras();
        if (extras == null) return null;

        String bpImagePath = extras.getString(Constants.EXTRA_BP_IMAGE_PATH);
        if (bpImagePath == null) return null;

        File bpImage = new File(bpImagePath);
        try {
            ExifInterface exif = new ExifInterface(bpImagePath);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

            int rotationDegrees = 0;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90)  rotationDegrees = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) rotationDegrees = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) rotationDegrees = 270;

            Bitmap decoded = Utils.decodeFile(bpImage);
            if (decoded == null) return null;

            Matrix matrix = new Matrix();
            matrix.postRotate(rotationDegrees);
            return Bitmap.createBitmap(decoded, 0, 0,
                    decoded.getWidth(), decoded.getHeight(), matrix, true);
        } catch (IOException e) {
            return Utils.decodeFile(bpImage);
        }
    }

    @Override
    protected void nextScreen() {
        Intent intent = new Intent(Review.this, CameraIntro.class);
        intent.putExtra(Constants.EXTRA_BP_IMAGE_FRAME, bpImageFrame);
        startActivity(intent);
    }
}
