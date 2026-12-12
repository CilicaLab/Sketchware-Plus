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

import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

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
    private static final int TOTAL_STEPS = 20;

    @SuppressLint("StaticFieldLeak")
    private static FloatingBuildProgressManager instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Only touched on the main thread
    private WindowManager windowManager;
    private View overlayView;
    private WindowManager.LayoutParams layoutParams;
    private CircularProgressIndicator circularProgress;
    private TextView tvPercent;
    private TextView tvStatus;
    private TextView tvTitle;
    private MaterialButton btnOpenApp;
    private MaterialCardView detailsCard;
    private MaterialCardView floatingCard;

    private volatile boolean isShowing = false;
    private volatile boolean isAppInBackground = false;
    private volatile boolean isErrorState = false;
    private boolean errorApplied = false; // main thread only, stops repeated shake

    private volatile String lastMessage = "Starting build...";
    private volatile int lastStep = 0;
    private volatile int maxStepSeen = 0;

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
            errorApplied = false;
            if (overlayView == null) return;

            try {
                ContextThemeWrapper themed = themed();
                int primaryColor = MaterialColors.getColor(themed, R.attr.colorPrimary, Color.BLUE);
                int onSurfaceColor = MaterialColors.getColor(themed, R.attr.colorOnSurface, Color.BLACK);
                int onSurfaceVariant = MaterialColors.getColor(themed, R.attr.colorOnSurfaceVariant, Color.GRAY);

                if (tvPercent != null) {
                    tvPercent.setText("0%");
                    tvPercent.setTextColor(onSurfaceColor);
                    tvPercent.setTextSize(11);
                }
                if (tvStatus != null) {
                    tvStatus.setText("Starting build...");
                    tvStatus.setTextColor(onSurfaceVariant);
                }
                if (tvTitle != null) {
                    tvTitle.setText("Building project...");
                    tvTitle.setTextColor(primaryColor);
                }
                if (btnOpenApp != null) {
                    btnOpenApp.setText("Open App");
                    btnOpenApp.setTextColor(primaryColor);
                }
                if (circularProgress != null) {
                    circularProgress.setIndicatorColor(primaryColor);
                    circularProgress.setIndeterminate(true);
                }
                if (floatingCard != null) {
                    floatingCard.setTranslationX(0f);
                    floatingCard.setStrokeColor(primaryColor);
                    floatingCard.setStrokeWidth(dp(2f));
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

                // dismissed again before this ran
                if (!isShowing) return;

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
                layoutParams.x = 24;
                layoutParams.y = 220;

                View view = LayoutInflater.from(themed()).inflate(R.layout.floating_build_progress_overlay, null);

                circularProgress = view.findViewById(R.id.floating_circular_progress);
                tvPercent = view.findViewById(R.id.tv_floating_percent);
                tvStatus = view.findViewById(R.id.tv_floating_status);
                tvTitle = view.findViewById(R.id.tv_floating_title);
                detailsCard = view.findViewById(R.id.floating_details_card);
                floatingCard = view.findViewById(R.id.floating_card);
                btnOpenApp = view.findViewById(R.id.btn_floating_open);

                setupTouchAndDragListener();
                if (btnOpenApp != null) {
                    btnOpenApp.setOnClickListener(v -> bringAppToForeground());
                }

                windowManager.addView(view, layoutParams);
                overlayView = view; // only set after addView succeeded
                
                view.setAlpha(0f);
                view.setScaleX(0.85f);
                view.setScaleY(0.85f);
                view.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(250)
                        .setInterpolator(new FastOutSlowInInterpolator())
                        .start();

                Log.d(TAG, "Floating progress overlay shown successfully");

                errorApplied = false;
                if (isErrorState) {
                    applyErrorStateValues();
                } else {
                    applyCurrentProgressValues(lastMessage, lastStep);
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to show floating progress overlay", e);
                clearViewRefs();
                isShowing = false;
            }
        });
    }

    public void updateProgress(String message, int step) {
        if (isErrorState) return;

        if (step > maxStepSeen) {
            maxStepSeen = step;
        }
        final int displayStep = maxStepSeen;
        this.lastMessage = message;
        this.lastStep = displayStep;

        if (isAppInBackground && !isShowing) {
            showOverlay();
        }

        if (isShowing) {
            mainHandler.post(() -> applyCurrentProgressValues(message, displayStep));
        }
    }

    public void showBuildError(String errorMessage) {
        this.isErrorState = true;
        this.lastMessage = (errorMessage != null && !errorMessage.isEmpty())
                ? errorMessage : "Build failed. Tap to view error details.";

        if (!isShowing && isAppInBackground) {
            showOverlay();
        }

        // posted after showOverlay's own post, so the view exists by then
        mainHandler.post(() -> {
            if (overlayView != null) applyErrorStateValues();
        });
    }

    private void applyCurrentProgressValues(String message, int step) {
        if (overlayView == null || isErrorState) return;

        try {
            int percent = Math.min(100, Math.max(0, (step * 100) / TOTAL_STEPS));

            if (circularProgress != null) {
                boolean indeterminate = step <= 0;
                if (circularProgress.isIndeterminate() != indeterminate) {
                    circularProgress.setIndeterminate(indeterminate);
                }
                if (!indeterminate) {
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
            int errorColor = MaterialColors.getColor(themed(), R.attr.colorError, Color.RED);

            if (tvPercent != null) {
                tvPercent.setText("!");
                tvPercent.setTextColor(errorColor);
                tvPercent.setTextSize(18);
            }
            if (tvStatus != null) {
                tvStatus.setText(lastMessage);
            }
            if (tvTitle != null) {
                tvTitle.setText("Build Failed");
                tvTitle.setTextColor(errorColor);
            }
            if (btnOpenApp != null) {
                btnOpenApp.setText("View Error");
                btnOpenApp.setTextColor(errorColor);
            }
            if (circularProgress != null) {
                circularProgress.setIndeterminate(false);
                circularProgress.setIndicatorColor(errorColor);
                circularProgress.setProgress(100, true);
            }
            if (floatingCard != null) {
                floatingCard.setStrokeColor(errorColor);
                floatingCard.setStrokeWidth(dp(2.5f));

                if (!errorApplied) { // shake once only
                    ObjectAnimator shake = ObjectAnimator.ofFloat(floatingCard, "translationX",
                            0f, 16f, -16f, 12f, -12f, 6f, -6f, 0f);
                    shake.setDuration(550);
                    shake.start();
                }
            }
            if (detailsCard != null && detailsCard.getVisibility() != View.VISIBLE) {
                detailsCard.setVisibility(View.VISIBLE);
            }
            errorApplied = true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to apply build error state", e);
        }
    }

    public synchronized void dismissOverlay() {
        if (!isShowing && overlayView == null) return;

        isShowing = false;
        maxStepSeen = 0;
        isErrorState = false;

        mainHandler.post(() -> {
            // a newer showOverlay() may already be queued/active: don't kill it
            if (isShowing) return;
            try {
                if (overlayView != null && windowManager != null) {
                    final View v = overlayView;
                    v.animate()
                            .alpha(0f)
                            .scaleX(0.85f)
                            .scaleY(0.85f)
                            .setDuration(200)
                            .setInterpolator(new FastOutSlowInInterpolator())
                            .withEndAction(() -> {
                                try {
                                    if (windowManager != null) {
                                        windowManager.removeView(v);
                                        Log.d(TAG, "Floating progress overlay dismissed");
                                    }
                                } catch (Exception e) {
                                    Log.e(TAG, "Error removing floating progress overlay view", e);
                                }
                            })
                            .start();
                }
            } catch (Exception e) {
                Log.e(TAG, "Error dismissing floating progress overlay", e);
            } finally {
                clearViewRefs();
                errorApplied = false;
            }
        });
    }

    public boolean isShowing() {
        return isShowing;
    }

    private void clearViewRefs() {
        overlayView = null;
        circularProgress = null;
        tvPercent = null;
        tvStatus = null;
        tvTitle = null;
        btnOpenApp = null;
        detailsCard = null;
        floatingCard = null;
        windowManager = null;
    }

    private ContextThemeWrapper themed() {
        return new ContextThemeWrapper(appContext, R.style.Theme_SketchwarePro);
    }

    private int dp(float v) {
        return (int) (appContext.getResources().getDisplayMetrics().density * v);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTouchAndDragListener() {
        if (floatingCard == null) return;

        final int touchSlop = dp(4f);

        floatingCard.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean isClick = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (layoutParams == null || windowManager == null || overlayView == null) return false;

                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isClick = true;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;
                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                            isClick = false;
                        }
                        if (!isClick) {
                            // gravity END: x grows toward the left
                            layoutParams.x = initialX - (int) dx;
                            layoutParams.y = initialY + (int) dy;
                            try {
                                windowManager.updateViewLayout(overlayView, layoutParams);
                            } catch (Exception e) {
                                Log.e(TAG, "Error updating window layout", e);
                            }
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (isClick) {
                            v.performClick();
                            toggleDetailsVisibility();
                        }
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        isClick = false;
                        return true;
                }
                return false;
            }
        });
    }

    private void toggleDetailsVisibility() {
        if (detailsCard == null) return;
        detailsCard.setVisibility(detailsCard.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        // WRAP_CONTENT window re-measures itself, no updateViewLayout needed
    }

    private void bringAppToForeground() {
        try {
            Intent intent = new Intent(appContext, DesignActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            appContext.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "DesignActivity launch failed, falling back to launcher intent", e);
            try {
                Intent launch = appContext.getPackageManager().getLaunchIntentForPackage(appContext.getPackageName());
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    appContext.startActivity(launch);
                }
            } catch (Exception e2) {
                Log.e(TAG, "Failed to bring app to foreground", e2);
            }
        }
        // overlay is removed by setAppInBackground(false) when the app resumes
    }
}