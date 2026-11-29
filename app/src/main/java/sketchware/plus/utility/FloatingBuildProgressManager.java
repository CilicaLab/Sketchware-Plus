package sketchware.plus.utility;

import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import com.besome.sketch.design.DesignActivity;

import sketchware.plus.R;

public class FloatingBuildProgressManager {

    private static final String TAG = "FloatingBuildProgress";
    public static final String PREF_KEY_FLOATING_PROGRESS = "P12_FLOATING_BUILD_PROGRESS";
    private static final String PREFS_NAME = "P12";

    @SuppressLint("StaticFieldLeak")
    private static FloatingBuildProgressManager instance;

    private final Context appContext;
    private WindowManager windowManager;
    private View overlayView;
    private WindowManager.LayoutParams layoutParams;

    private CircularProgressIndicator circularProgress;
    private TextView tvPercent;
    private TextView tvStatus;
    private MaterialCardView detailsCard;
    private MaterialCardView floatingCard;

    private volatile boolean isShowing = false;
    private volatile boolean isAppInBackground = false;
    private volatile boolean isErrorState = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String lastMessage = "Starting build...";
    private int lastStep = 0;
    private int maxStepSeen = 0;

    private FloatingBuildProgressManager(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static synchronized FloatingBuildProgressManager getInstance(Context context) {
        if (instance == null) {
            instance = new FloatingBuildProgressManager(context);
        }
        return instance;
    }

    public static boolean isFeatureEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(PREF_KEY_FLOATING_PROGRESS, false);
    }

    public static boolean hasOverlayPermission(Context context) {
        return Settings.canDrawOverlays(context);
    }

    public void setAppInBackground(boolean inBackground) {
        this.isAppInBackground = inBackground;
        Log.d(TAG, "setAppInBackground: " + inBackground);
        if (!inBackground) {
            dismissOverlay();
        }
    }

    public boolean isAppInBackground() {
        return isAppInBackground;
    }

    public void resetProgress() {
        this.maxStepSeen = 0;
        this.lastStep = 0;
        this.lastMessage = "Starting build...";
        this.isErrorState = false;

        mainHandler.post(() -> {
            if (overlayView == null) return;

            try {
                ContextThemeWrapper themedContext = new ContextThemeWrapper(appContext, R.style.Theme_SketchwarePro);
                int primaryColor = MaterialColors.getColor(themedContext, R.attr.colorPrimary, Color.BLUE);
                int onSurfaceColor = MaterialColors.getColor(themedContext, R.attr.colorOnSurface, Color.BLACK);
                int onSurfaceVariant = MaterialColors.getColor(themedContext, R.attr.colorOnSurfaceVariant, Color.GRAY);

                if (tvPercent != null) {
                    tvPercent.setText("0%");
                    tvPercent.setTextColor(onSurfaceColor);
                    tvPercent.setTextSize(12);
                }

                if (tvStatus != null) {
                    tvStatus.setText("Starting build...");
                    tvStatus.setTextColor(onSurfaceVariant);
                }

                TextView tvTitle = overlayView.findViewById(R.id.tv_floating_title);
                if (tvTitle != null) {
                    tvTitle.setText("Building project...");
                    tvTitle.setTextColor(primaryColor);
                }

                MaterialButton btnOpenApp = overlayView.findViewById(R.id.btn_floating_open);
                if (btnOpenApp != null) {
                    btnOpenApp.setText("Open App");
                    btnOpenApp.setTextColor(primaryColor);
                }

                if (circularProgress != null) {
                    circularProgress.setIndicatorColor(primaryColor);
                    circularProgress.setIndeterminate(true);
                }

                if (floatingCard != null) {
                    floatingCard.setStrokeColor(primaryColor);
                    floatingCard.setStrokeWidth((int) (appContext.getResources().getDisplayMetrics().density * 2.0f));
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to reset floating progress UI", e);
            }
        });
    }

    public synchronized void showOverlay() {
        if (isShowing) return;
        if (!isAppInBackground) return;
        if (!isFeatureEnabled(appContext) || !hasOverlayPermission(appContext)) return;

        isShowing = true;

        mainHandler.post(() -> {
            try {
                if (overlayView != null) return;

                windowManager = (WindowManager) appContext.getSystemService(Context.WINDOW_SERVICE);
                if (windowManager == null) {
                    isShowing = false;
                    return;
                }

                layoutParams = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );

                layoutParams.gravity = Gravity.TOP | Gravity.END;
                layoutParams.x = 48;
                layoutParams.y = 220;

                ContextThemeWrapper themedContext = new ContextThemeWrapper(appContext, R.style.Theme_SketchwarePro);
                overlayView = LayoutInflater.from(themedContext).inflate(R.layout.floating_build_progress_overlay, null);

                circularProgress = overlayView.findViewById(R.id.floating_circular_progress);
                tvPercent = overlayView.findViewById(R.id.tv_floating_percent);
                tvStatus = overlayView.findViewById(R.id.tv_floating_status);
                detailsCard = overlayView.findViewById(R.id.floating_details_card);
                floatingCard = overlayView.findViewById(R.id.floating_card);
                MaterialButton btnOpenApp = overlayView.findViewById(R.id.btn_floating_open);

                setupTouchAndDragListener();

                if (btnOpenApp != null) {
                    btnOpenApp.setOnClickListener(v -> bringAppToForeground());
                }

                windowManager.addView(overlayView, layoutParams);
                Log.d(TAG, "Floating progress overlay shown successfully");

                if (isErrorState) {
                    applyErrorStateValues();
                } else {
                    applyCurrentProgressValues(lastMessage, lastStep);
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to show floating progress overlay", e);
                isShowing = false;
                overlayView = null;
            }
        });
    }

    public void updateProgress(String message, int step) {
        if (isErrorState) return;

        if (step > maxStepSeen) {
            maxStepSeen = step;
        }
        int displayStep = maxStepSeen;
        this.lastMessage = message;
        this.lastStep = displayStep;

        if (isAppInBackground && !isShowing) {
            if (isFeatureEnabled(appContext) && hasOverlayPermission(appContext)) {
                showOverlay();
            }
        }

        if (isShowing) {
            mainHandler.post(() -> applyCurrentProgressValues(message, displayStep));
        }
    }

    public void showBuildError(String errorMessage) {
        this.isErrorState = true;
        this.lastMessage = (errorMessage != null && !errorMessage.isEmpty()) ? errorMessage : "Build failed. Tap to view error details.";

        if (!isShowing) {
            if (isFeatureEnabled(appContext) && hasOverlayPermission(appContext) && isAppInBackground) {
                showOverlay();
            }
        }

        if (isShowing || overlayView != null) {
            mainHandler.post(this::applyErrorStateValues);
        }
    }

    private void applyCurrentProgressValues(String message, int step) {
        if (overlayView == null || isErrorState) return;

        try {
            int totalSteps = 20;
            int percent = Math.min(100, Math.max(0, (step * 100) / totalSteps));

            if (circularProgress != null) {
                boolean isIndeterminate = (step <= 0);
                circularProgress.setIndeterminate(isIndeterminate);
                if (!isIndeterminate) {
                    circularProgress.setProgress(percent, true);
                }
            }

            if (tvPercent != null) {
                tvPercent.setText(percent + "%");
            }

            if (tvStatus != null && message != null) {
                tvStatus.setText(message);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to update floating progress overlay", e);
        }
    }

    private void applyErrorStateValues() {
        if (overlayView == null) return;

        try {
            ContextThemeWrapper themedContext = new ContextThemeWrapper(appContext, R.style.Theme_SketchwarePro);
            int errorColor = MaterialColors.getColor(themedContext, R.attr.colorError, Color.RED);

            // 1. Text updates
            if (tvPercent != null) {
                tvPercent.setText("!");
                tvPercent.setTextColor(errorColor);
                tvPercent.setTextSize(22);
            }

            if (tvStatus != null) {
                tvStatus.setText(lastMessage);
            }

            TextView tvTitle = overlayView.findViewById(R.id.tv_floating_title);
            if (tvTitle != null) {
                tvTitle.setText("Build Failed");
                tvTitle.setTextColor(errorColor);
            }

            MaterialButton btnOpenApp = overlayView.findViewById(R.id.btn_floating_open);
            if (btnOpenApp != null) {
                btnOpenApp.setText("View Error");
                btnOpenApp.setTextColor(errorColor);
            }

            // 2. Circular progress turns red
            if (circularProgress != null) {
                circularProgress.setIndeterminate(false);
                circularProgress.setIndicatorColor(errorColor);
                circularProgress.setProgress(100, true);
            }

            // 3. Card stroke turns red
            if (floatingCard != null) {
                floatingCard.setStrokeColor(errorColor);
                floatingCard.setStrokeWidth((int) (appContext.getResources().getDisplayMetrics().density * 2.5f));

                // 4. Smooth shake / error attention animation
                ObjectAnimator shakeAnimator = ObjectAnimator.ofFloat(floatingCard, "translationX", 0f, 16f, -16f, 12f, -12f, 6f, -6f, 0f);
                shakeAnimator.setDuration(550);
                shakeAnimator.start();
            }

            // Expand details card so error message is immediately visible
            if (detailsCard != null && detailsCard.getVisibility() != View.VISIBLE) {
                detailsCard.setVisibility(View.VISIBLE);
                if (windowManager != null && layoutParams != null) {
                    windowManager.updateViewLayout(overlayView, layoutParams);
                }
            }

            Log.d(TAG, "Floating build error state applied");
        } catch (Exception e) {
            Log.e(TAG, "Failed to apply build error state", e);
        }
    }

    public synchronized void dismissOverlay() {
        if (!isShowing && overlayView == null) return;

        isShowing = false;
        isErrorState = false;
        maxStepSeen = 0;

        mainHandler.post(() -> {
            try {
                if (overlayView != null && windowManager != null) {
                    windowManager.removeView(overlayView);
                    Log.d(TAG, "Floating progress overlay dismissed");
                }
            } catch (Exception e) {
                Log.e(TAG, "Error dismissing floating progress overlay", e);
            } finally {
                overlayView = null;
                circularProgress = null;
                tvPercent = null;
                tvStatus = null;
                detailsCard = null;
                floatingCard = null;
                windowManager = null;
                isShowing = false;
                isErrorState = false;
            }
        });
    }

    public boolean isShowing() {
        return isShowing;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTouchAndDragListener() {
        if (floatingCard == null) return;

        floatingCard.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean isClick = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (layoutParams == null || windowManager == null || overlayView == null) return false;

                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isClick = true;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float deltaX = event.getRawX() - initialTouchX;
                        float deltaY = event.getRawY() - initialTouchY;

                        if (Math.abs(deltaX) > 10 || Math.abs(deltaY) > 10) {
                            isClick = false;
                        }

                        layoutParams.x = initialX - (int) deltaX;
                        layoutParams.y = initialY + (int) deltaY;

                        try {
                            windowManager.updateViewLayout(overlayView, layoutParams);
                        } catch (Exception e) {
                            Log.e(TAG, "Error updating window layout", e);
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (isClick) {
                            toggleDetailsVisibility();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void toggleDetailsVisibility() {
        if (detailsCard != null) {
            int currentVis = detailsCard.getVisibility();
            detailsCard.setVisibility(currentVis == View.VISIBLE ? View.GONE : View.VISIBLE);
            if (windowManager != null && overlayView != null && layoutParams != null) {
                try {
                    windowManager.updateViewLayout(overlayView, layoutParams);
                } catch (Exception e) {
                    Log.e(TAG, "Error updating window layout after toggle", e);
                }
            }
        }
    }

    private void bringAppToForeground() {
        try {
            Intent intent = new Intent(appContext, DesignActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            appContext.startActivity(intent);
            dismissOverlay();
        } catch (Exception e) {
            Log.e(TAG, "Failed to bring app to foreground", e);
        }
    }
}
