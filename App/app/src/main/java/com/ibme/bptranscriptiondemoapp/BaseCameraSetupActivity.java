package com.ibme.bptranscriptiondemoapp;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.ibme.bptranscriptiondemoapp.utils.Constants;
import com.ibme.bptranscriptiondemoapp.utils.Utils;

/**
 * Abstract base for the camera-intro / setup screen. Lets the user choose
 * a BP monitor frame overlay (Omron M7, Square, Tilted, or None) from a
 * dropdown before proceeding to the capture screen.
 *
 * The selected frame type is passed forward via {@link Constants#EXTRA_BP_IMAGE_FRAME}
 * so the camera screen can draw the matching overlay.
 */
public abstract class BaseCameraSetupActivity extends BaseActivity {
    private ImageButton camera;
    private Button frameDropdown;
    private ImageView frameImage;
    protected String bpImageFrame = "";

    private static final String TAG = "BaseCameraSetupActivity";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle extras = getIntent().getExtras();
        bpImageFrame = (extras != null && extras.getString(Constants.EXTRA_BP_IMAGE_FRAME) != null)
                ? extras.getString(Constants.EXTRA_BP_IMAGE_FRAME)
                : "None";

        Utils.getScreenDimensions(this);
        setContentView(R.layout.camera_intro);
        initializeViews();
        initializeListeners();
        updateFrameImage(bpImageFrame);

        Log.i(TAG, "Setup with frame: " + bpImageFrame);
    }

    public void initializeViews() {
        camera = (ImageButton) findViewById(R.id.camera);
        frameDropdown = findViewById(R.id.dropdownButton);
        frameImage = findViewById(R.id.maskType);

        ((TextView) findViewById(R.id.leftText)).setText(BuildConfig.VERSION_NAME);
        ((TextView) findViewById(R.id.rightText)).setText(Constants.APP_NAME);
    }

    public void initializeListeners() {
        camera.setOnClickListener(v -> nextScreen());

        frameDropdown.setOnClickListener(view -> {
            LayoutInflater inflater = LayoutInflater.from(view.getContext());
            View popupView = inflater.inflate(R.layout.dropdown_menu, null);

            PopupWindow popupWindow = new PopupWindow(
                    popupView,
                    view.getWidth(),
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    true);
            popupWindow.setElevation(8f);

            ImageView omron_m7 = popupView.findViewById(R.id.omron_m7);
            ImageView square   = popupView.findViewById(R.id.square);
            ImageView tilted   = popupView.findViewById(R.id.tilted);
            ImageView none     = popupView.findViewById(R.id.none);

            omron_m7.setOnClickListener(v -> {
                bpImageFrame = v.getContentDescription().toString();
                updateFrameImage(bpImageFrame);
                popupWindow.dismiss();
            });
            square.setOnClickListener(v -> {
                bpImageFrame = v.getContentDescription().toString();
                updateFrameImage(bpImageFrame);
                popupWindow.dismiss();
            });
            tilted.setOnClickListener(v -> {
                bpImageFrame = v.getContentDescription().toString();
                updateFrameImage(bpImageFrame);
                popupWindow.dismiss();
            });
            none.setOnClickListener(v -> {
                bpImageFrame = v.getContentDescription().toString();
                updateFrameImage(bpImageFrame);
                popupWindow.dismiss();
            });

            popupWindow.showAsDropDown(view, 0, 8);
        });
    }

    /** Loads the overlay image that matches the selected BP monitor frame type. */
    private void updateFrameImage(String frameType) {
        if ("Omron M7".equals(frameType)) {
            Glide.with(this).load(R.drawable.bp_overlay_omron_m7).into(frameImage);
        } else if ("Square".equals(frameType)) {
            Glide.with(this).load(R.drawable.bp_overlay_square).into(frameImage);
        } else if ("Tilted".equals(frameType)) {
            Glide.with(this).load(R.drawable.bp_overlay_tilted).into(frameImage);
        } else {
            // Use setImageResource directly for the vector drawable so it
            // renders at full resolution.
            frameImage.setImageResource(R.drawable.no_overlay);
        }
    }
}
