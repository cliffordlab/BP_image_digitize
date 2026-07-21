package com.ibme.bptranscriptiondemoapp.utils;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Point;
import android.view.Display;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Screen-dimension helpers and a bitmap decoder for the review screen.
 */
public class Utils {
    private static Display display;
    private static Window window;
    private static Point size;
    private static int dHeight;
    private static ViewGroup.LayoutParams params;

    /** Caches the current screen dimensions for use by {@link #setButtonSize}. */
    public static void getScreenDimensions(Activity activity) {
        display = activity.getWindowManager().getDefaultDisplay();
        window = activity.getWindow();
        window.getDecorView().getWidth();
        size = new Point();
        display.getSize(size);
        dHeight = size.y;
    }

    /** Sizes a button to 20% of the screen height (square). */
    public static void setButtonSize(Button button) {
        params = button.getLayoutParams();
        int dim = (int) (dHeight * 0.20);
        params.width = dim;
        params.height = dim;
        button.setLayoutParams(params);
    }

    /**
     * Decodes the file {@code f} into a full-resolution Bitmap.
     *
     * Returns {@code null} if the file cannot be read.
     */
    public static Bitmap decodeFile(File f) {
        try (FileInputStream fis = new FileInputStream(f)) {
            return BitmapFactory.decodeStream(fis);
        } catch (FileNotFoundException e) {
            return null;
        } catch (IOException e) {
            return null;
        }
    }
}
