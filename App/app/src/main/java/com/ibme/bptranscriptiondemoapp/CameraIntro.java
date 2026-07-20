package com.ibme.bptranscriptiondemoapp;

import android.content.Intent;

import com.ibme.bptranscriptiondemoapp.utils.Constants;

/**
 * Setup screen shown before capture. Lets the user choose a BP monitor overlay
 * (Omron M7, Square, Tilted, or None) via a dropdown, then advances to
 * {@link TakePhoto} with the selected frame type. Choosing a certain BP monitor overlay
 * does not affect the input of the SMART-BP model.
 */
public class CameraIntro extends BaseCameraSetupActivity {
	@Override
	protected void nextScreen() {
        Intent intent = new Intent(CameraIntro.this, TakePhoto.class);
        intent.putExtra(Constants.EXTRA_BP_IMAGE_FRAME, bpImageFrame);
        startActivity(intent);
	}
}

