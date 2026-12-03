package com.besome.sketch.editor.view;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Status bar header for the Sketchware layout canvas preview.
 * Live time, signal, Wi-Fi and a One UI 8.5 (Galaxy S26) style battery:
 * wide thin capsule, percentage number INSIDE the pill, fill level with
 * inverted text colour over the filled part, green when charging.
 */
public class CanvasStatusBarView extends LinearLayout {

    private TextView tvTimeDate;
    private TextView tvFileName;
    private SignalBarView signalBarView;
    private WifiIconView wifiIconView;
    private BatteryPillView batteryView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private BroadcastReceiver batteryReceiver;
    private BroadcastReceiver timeReceiver;
    private ConnectivityManager.NetworkCallback networkCallback;

    private SimpleDateFormat timeFormat;
    private boolean lastIs24Hour;
    private boolean formatReady = false;

    public CanvasStatusBarView(Context context) {
        super(context);
        init(context);
    }

    public CanvasStatusBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CanvasStatusBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setOrientation(LinearLayout.HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int paddingPx = dp(this, 12);
        setPadding(paddingPx, 0, paddingPx, 0);

        // Left: time + file name
        LinearLayout leftContainer = new LinearLayout(context);
        leftContainer.setOrientation(LinearLayout.HORIZONTAL);
        leftContainer.setGravity(Gravity.CENTER_VERTICAL);

        tvTimeDate = new TextView(context);
        tvTimeDate.setTextColor(Color.WHITE);
        tvTimeDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTimeDate.setTypeface(Typeface.DEFAULT_BOLD);
        tvTimeDate.setSingleLine(true);
        leftContainer.addView(tvTimeDate);

        tvFileName = new TextView(context);
        tvFileName.setTextColor(0xDDFFFFFF);
        tvFileName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tvFileName.setPadding(dp(this, 8), 0, 0, 0);
        tvFileName.setSingleLine(true);
        tvFileName.setEllipsize(TextUtils.TruncateAt.END);
        leftContainer.addView(tvFileName);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        addView(leftContainer, leftParams);

        // Right: signal + wifi + battery
        LinearLayout rightContainer = new LinearLayout(context);
        rightContainer.setOrientation(LinearLayout.HORIZONTAL);
        rightContainer.setGravity(Gravity.CENTER_VERTICAL);

        signalBarView = new SignalBarView(context);
        LinearLayout.LayoutParams signalParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(this, 22));
        signalParams.setMarginEnd(dp(this, 8));
        rightContainer.addView(signalBarView, signalParams);

        wifiIconView = new WifiIconView(context);
        LinearLayout.LayoutParams wifiParams = new LinearLayout.LayoutParams(dp(this, 22), dp(this, 22));
        wifiParams.setMarginEnd(dp(this, 8));
        rightContainer.addView(wifiIconView, wifiParams);

        batteryView = new BatteryPillView(context);
        LinearLayout.LayoutParams batteryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(this, 22));
        rightContainer.addView(batteryView, batteryParams);

        addView(rightContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateTimeAndDate();
        checkNetworkStatus();
    }

    public void setFileName(String fileName) {
        if (tvFileName == null) return;
        if (fileName != null && !fileName.isEmpty()) {
            tvFileName.setText("•  " + fileName);
            tvFileName.setVisibility(View.VISIBLE);
        } else {
            tvFileName.setVisibility(View.GONE);
        }
    }

    private void updateTimeAndDate() {
        Context context = getContext();
        if (context == null || tvTimeDate == null) return;
        boolean is24Hour = android.text.format.DateFormat.is24HourFormat(context);
        if (!formatReady || is24Hour != lastIs24Hour) {
            timeFormat = new SimpleDateFormat(is24Hour ? "HH:mm" : "h:mm", Locale.getDefault());
            lastIs24Hour = is24Hour;
            formatReady = true;
        }
        tvTimeDate.setText(timeFormat.format(new Date()));
    }

    private void handleBatteryIntent(Intent intent) {
        if (intent == null || batteryView == null) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugState = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);

        int pct = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : 100;
        boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL
                || plugState > 0;
        batteryView.setBattery(pct, isCharging);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Context context = getContext();
        if (context == null) return;

        // Battery (sticky: returns current state immediately)
        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (intent != null && Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                    handleBatteryIntent(intent);
                }
            }
        };
        Intent sticky = context.registerReceiver(batteryReceiver,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        handleBatteryIntent(sticky);

        // Time
        timeReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                updateTimeAndDate();
            }
        };
        IntentFilter timeFilter = new IntentFilter();
        timeFilter.addAction(Intent.ACTION_TIME_TICK);
        timeFilter.addAction(Intent.ACTION_TIME_CHANGED);
        timeFilter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        context.registerReceiver(timeReceiver, timeFilter);
        updateTimeAndDate();

        registerNetworkCallback(context);
        checkNetworkStatus();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Context context = getContext();
        if (context != null) {
            if (batteryReceiver != null) {
                try { context.unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
                batteryReceiver = null;
            }
            if (timeReceiver != null) {
                try { context.unregisterReceiver(timeReceiver); } catch (Exception ignored) {}
                timeReceiver = null;
            }
            unregisterNetworkCallback(context);
        }
        handler.removeCallbacksAndMessages(null);
    }

    private void registerNetworkCallback(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    handler.post(CanvasStatusBarView.this::checkNetworkStatus);
                }

                @Override
                public void onLost(@NonNull Network network) {
                    handler.post(CanvasStatusBarView.this::checkNetworkStatus);
                }

                @Override
                public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities capabilities) {
                    handler.post(CanvasStatusBarView.this::checkNetworkStatus);
                }
            };
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(networkCallback);
            } else {
                cm.registerNetworkCallback(new NetworkRequest.Builder().build(), networkCallback);
            }
        } catch (Exception ignored) {
            networkCallback = null;
        }
    }

    private void unregisterNetworkCallback(Context context) {
        try {
            if (networkCallback != null) {
                ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(networkCallback);
            }
        } catch (Exception ignored) {
        } finally {
            networkCallback = null;
        }
    }

    @SuppressWarnings("deprecation")
    private void checkNetworkStatus() {
        Context context = getContext();
        if (context == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;

            boolean isWifi = false;
            boolean isCellular = false;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNet = cm.getActiveNetwork();
                if (activeNet != null) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(activeNet);
                    if (caps != null) {
                        isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                        isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                    }
                }
            } else {
                android.net.NetworkInfo info = cm.getActiveNetworkInfo();
                if (info != null && info.isConnected()) {
                    isWifi = info.getType() == ConnectivityManager.TYPE_WIFI;
                    isCellular = info.getType() == ConnectivityManager.TYPE_MOBILE;
                }
            }

            if (wifiIconView != null) wifiIconView.setWifiConnected(isWifi);

            if (signalBarView != null) {
                signalBarView.setSignalState(4, isCellular ? getCellularBadge(context) : "");
            }
        } catch (Exception ignored) {}
    }

    /** Real network generation when permission allows it, otherwise no badge (no fake 5G). */
    @SuppressWarnings("deprecation")
    private String getCellularBadge(Context context) {
        try {
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) return "";
            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    ? tm.getDataNetworkType() : tm.getNetworkType();
            switch (type) {
                case 20: return "5G";   // NETWORK_TYPE_NR
                case 13: return "LTE";  // NETWORK_TYPE_LTE
                case 3: case 8: case 9: case 10: case 15: return "3G";
                case 1: case 2: case 4: return "E";
                default: return "";
            }
        } catch (Exception e) {
            return "";
        }
    }

    private static int dp(View v, float dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, v.getResources().getDisplayMetrics());
    }

    private static float sp(View v, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, v.getResources().getDisplayMetrics());
    }

    // =========================================================================
    // One UI 8.5 (S26) battery: wide thin capsule, number inside
    // =========================================================================
    public static class BatteryPillView extends View {
        private int batteryLevel = 85;
        private boolean isCharging = false;

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boltPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pillPath = new Path();
        private final Path boltPath = new Path();
        private final RectF pillRect = new RectF();

        public BatteryPillView(Context context) {
            super(context);
            init();
        }

        public BatteryPillView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            trackPaint.setStyle(Paint.Style.FILL);
            trackPaint.setColor(0x66FFFFFF); // translucent empty part

            fillPaint.setStyle(Paint.Style.FILL);

            textPaint.setTextSize(sp(this, 11f));
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            textPaint.setTextAlign(Paint.Align.CENTER);

            boltPaint.setStyle(Paint.Style.FILL);
            boltPaint.setColor(Color.WHITE);
        }

        public void setBattery(int level, boolean charging) {
            int clamped = Math.max(0, Math.min(100, level));
            if (clamped == batteryLevel && charging == isCharging) return;
            this.batteryLevel = clamped;
            this.isCharging = charging;
            requestLayout();
            invalidate();
        }

        private float boltWidth() {
            return isCharging ? dp(this, 9) : 0f;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = (int) (boltWidth() + dp(this, 30));
            int h = dp(this, 22);
            setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int height = getHeight();

            float pillW = dp(this, 30);
            float pillH = dp(this, 15);
            float left = getWidth() - pillW;
            float top = (height - pillH) / 2f;
            float radius = pillH / 2f; // full capsule

            pillRect.set(left, top, left + pillW, top + pillH);
            pillPath.reset();
            pillPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW);

            // Fill colour
            int fillColor;
            boolean lowRed = false;
            if (isCharging) {
                fillColor = 0xFF34C759;
            } else if (batteryLevel <= 15) {
                fillColor = 0xFFFF3B30;
                lowRed = true;
            } else {
                fillColor = Color.WHITE;
            }
            fillPaint.setColor(fillColor);

            String pct = String.valueOf(batteryLevel);
            float textX = pillRect.centerX();
            float textY = pillRect.centerY() - ((textPaint.descent() + textPaint.ascent()) / 2f);

            // 1) track + number (white) on empty part
            canvas.drawPath(pillPath, trackPaint);
            textPaint.setColor(Color.WHITE);
            canvas.drawText(pct, textX, textY, textPaint);

            // 2) filled part clipped to the capsule, number inverted on top
            float fillRight = pillRect.left + pillW * (batteryLevel / 100f);
            if (batteryLevel > 0) {
                canvas.save();
                canvas.clipPath(pillPath);
                canvas.clipRect(pillRect.left, pillRect.top, fillRight, pillRect.bottom);
                canvas.drawRect(pillRect, fillPaint);
                textPaint.setColor(lowRed ? Color.WHITE : 0xFF111111);
                canvas.drawText(pct, textX, textY, textPaint);
                canvas.restore();
            }

            // 3) charging bolt left of the pill
            if (isCharging) {
                float bw = dp(this, 6);
                float bh = dp(this, 12);
                float cx = left - dp(this, 4);
                float cy = height / 2f;

                boltPath.reset();
                boltPath.moveTo(cx + bw * 0.15f, cy - bh * 0.5f);
                boltPath.lineTo(cx - bw * 0.5f, cy + bh * 0.08f);
                boltPath.lineTo(cx - bw * 0.05f, cy + bh * 0.08f);
                boltPath.lineTo(cx - bw * 0.15f, cy + bh * 0.5f);
                boltPath.lineTo(cx + bw * 0.5f, cy - bh * 0.08f);
                boltPath.lineTo(cx + bw * 0.05f, cy - bh * 0.08f);
                boltPath.close();
                canvas.drawPath(boltPath, boltPaint);
            }
        }
    }

    // =========================================================================
    // Signal bars + network badge
    // =========================================================================
    public static class SignalBarView extends View {
        private int signalLevel = 4; // 0..4
        private String badge = "";
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF barRect = new RectF();

        public SignalBarView(Context context) {
            super(context);
            init();
        }

        public SignalBarView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            barPaint.setStyle(Paint.Style.FILL);
            badgePaint.setColor(Color.WHITE);
            badgePaint.setTextSize(sp(this, 13f));
            badgePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }

        public void setSignalState(int level, String badgeText) {
            this.signalLevel = Math.max(0, Math.min(4, level));
            this.badge = badgeText == null ? "" : badgeText;
            requestLayout();
            invalidate();
        }

        private float badgeBlock() {
            return badge.isEmpty() ? 0f : badgePaint.measureText(badge) + dp(this, 4);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = (int) (badgeBlock() + dp(this, 20));
            int h = dp(this, 22);
            setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int height = getHeight();

            if (!badge.isEmpty()) {
                float fontY = (height / 2f) - ((badgePaint.descent() + badgePaint.ascent()) / 2f);
                canvas.drawText(badge, 0, fontY, badgePaint);
            }

            float startX = badgeBlock();
            float barWidth = dp(this, 3.2f);
            float barGap = dp(this, 2.0f);
            float maxBarHeight = dp(this, 15f);
            float radius = dp(this, 1.2f);

            for (int i = 0; i < 4; i++) {
                float barH = maxBarHeight * ((i + 1) / 4f);
                float l = startX + i * (barWidth + barGap);
                float t = (height / 2f) + (maxBarHeight / 2f) - barH;
                float b = (height / 2f) + (maxBarHeight / 2f);

                barPaint.setColor(i < signalLevel ? Color.WHITE : 0x4DFFFFFF);
                barRect.set(l, t, l + barWidth, b);
                canvas.drawRoundRect(barRect, radius, radius, barPaint);
            }
        }
    }

    // =========================================================================
    // Wi-Fi icon (dot + 3 arcs)
    // =========================================================================
    public static class WifiIconView extends View {
        private boolean isWifiConnected = false;
        private final Paint wifiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();

        public WifiIconView(Context context) {
            super(context);
            init();
        }

        public WifiIconView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            wifiPaint.setStrokeCap(Paint.Cap.ROUND);
            wifiPaint.setStrokeWidth(dp(this, 2.0f));
            wifiPaint.setColor(Color.WHITE);
            setVisibility(View.GONE);
        }

        public void setWifiConnected(boolean connected) {
            this.isWifiConnected = connected;
            setVisibility(connected ? View.VISIBLE : View.GONE);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!isWifiConnected) return;

            float cx = getWidth() / 2f;
            float cy = getHeight() * 0.74f;

            wifiPaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, dp(this, 1.8f), wifiPaint);

            wifiPaint.setStyle(Paint.Style.STROKE);
            float[] radii = { dp(this, 5f), dp(this, 8.5f), dp(this, 12f) };
            for (float r : radii) {
                arc.set(cx - r, cy - r, cx + r, cy + r);
                canvas.drawArc(arc, 225, 90, false, wifiPaint);
            }
        }
    }
}