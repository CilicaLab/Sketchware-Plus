package com.besome.sketch.lib.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Window;
import android.widget.TextView;

import androidx.core.view.WindowCompat;

import com.airbnb.lottie.LottieAnimationView;

import mod.hey.studios.util.Helper;
import sketchware.plus.R;

public class LoadingDialog extends Dialog {

    private final LottieAnimationView animationView;

    public LoadingDialog(Context context) {
        super(context, R.style.progress);
        setContentView(R.layout.progress);
        animationView = findViewById(R.id.anim_sketchware);
        TextView tvProgress = findViewById(R.id.tv_progress);
        tvProgress.setText(Helper.getResString(R.string.common_message_loading));
        super.setCancelable(false);

        Window window = getWindow();
        if (window != null) {
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            WindowCompat.setDecorFitsSystemWindows(window, false);
        }
    }

    @Override
    public void show() {
        Context context = getContext();
        if (context instanceof Activity activity) {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
        }
        try {
            if (!isShowing()) {
                super.show();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void dismiss() {
        try {
            if (isShowing()) {
                super.dismiss();
            }
        } catch (Exception ignored) {
        }
    }

    public void cancelAnimation() {
        if (animationView != null && animationView.isAnimating()) {
            animationView.cancelAnimation();
        }
    }

    public void pauseAnimation() {
        if (animationView != null && animationView.isAnimating()) {
            animationView.pauseAnimation();
        }
    }

    public void resumeAnimation() {
        if (animationView != null && !animationView.isAnimating()) {
            animationView.resumeAnimation();
        }
    }

}
