package com.ibme.bptranscriptiondemoapp;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Root activity that all screens extend. Holds shared BP result state and
 * provides a timed "retake image" confirmation dialog.
 */
public abstract class BaseActivity extends Activity {

    /** Auto-dismiss delay for the retake confirmation dialog (ms). */
    private static final int RETAKE_DIALOG_TIMEOUT_MS = 2000;

    // Shared BP results: written by BaseCameraActivity after SMART-BP inference,
    // read by BaseReviewActivity to populate the result display.
    protected static int yolo_sbp;
    protected static int yolo_dbp;
    protected static int yolo_pulse;

    /** Implemented by each screen to advance to the next activity in the flow. */
    protected abstract void nextScreen();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    /**
     * Shows a full-screen dialog prompting the user to retake the image, then
     * calls {@code onDismiss} after {@link #RETAKE_DIALOG_TIMEOUT_MS} ms.
     */
    public void showRetakeDialog(Runnable onDismiss) {
        if (isFinishing() || isDestroyed()) return;

        Dialog alertRetakeDialog = new Dialog(this);
        alertRetakeDialog.setContentView(R.layout.retake_image_dialog);

        ImageView imageView = alertRetakeDialog.findViewById(R.id.retake_image_view);
        TextView textView = alertRetakeDialog.findViewById(R.id.text_below_image);
        imageView.setImageResource(R.drawable.retake_image);
        textView.setText("Please retake picture");

        alertRetakeDialog.getWindow()
                .setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        alertRetakeDialog.show();
        alertRetakeDialog.getWindow().setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (alertRetakeDialog.isShowing()) {
                alertRetakeDialog.dismiss();
            }
            onDismiss.run();
        }, RETAKE_DIALOG_TIMEOUT_MS);
    }
}
