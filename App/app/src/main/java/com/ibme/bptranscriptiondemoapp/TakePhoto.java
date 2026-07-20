package com.ibme.bptranscriptiondemoapp;

import android.content.Intent;
import android.os.Environment;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.ibme.bptranscriptiondemoapp.utils.Constants;

import java.io.File;

/**
 * Camera capture screen. Saves the captured JPEG to external storage under
 * {@link com.ibme.bptranscriptiondemoapp.utils.Constants#ROOT_NAME}, runs SMART-BP
 * inference via {@link BaseCameraActivity}, and advances to {@link Review} with
 * the image path and selected BP monitor frame type.
 */
public class TakePhoto extends BaseCameraActivity {
    private String bpImagePath;

	@Override
	protected File getPhoto() {
        File rootPath = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), Constants.ROOT_NAME);
        if (!rootPath.exists()) {
            rootPath.mkdirs();
        }
        File bpImage = new File(rootPath, Constants.IMAGE_PREFIX + System.currentTimeMillis() + ".jpg");
        bpImagePath = bpImage.getPath();
        return bpImage;
	}

	@Override
	protected void nextScreen() {
        Intent intent = new Intent(TakePhoto.this, Review.class);
        intent.putExtra(Constants.EXTRA_BP_IMAGE_PATH, bpImagePath);
        intent.putExtra(Constants.EXTRA_BP_IMAGE_FRAME, bpImageFrame);
        startActivity(intent);
	}

	@Override
	protected void setOverlay(ImageView overlay) {
        if (bpImageFrame.equals("Omron M7")) {
            Glide.with(this)
                    .load(R.drawable.bp_overlay_omron_m7)
                    .into(overlay);
        } else if (bpImageFrame.equals("Square")) {
            Glide.with(this)
                    .load(R.drawable.bp_overlay_square)
                    .into(overlay);
        } else if (bpImageFrame.equals("Tilted")) {
            Glide.with(this)
                    .load(R.drawable.bp_overlay_tilted)
                    .into(overlay);
        } else {
            return;
        }
	}
}
