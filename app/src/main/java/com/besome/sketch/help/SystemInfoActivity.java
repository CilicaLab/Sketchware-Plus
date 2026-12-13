package com.besome.sketch.help;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Build.VERSION;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.besome.sketch.lib.ui.PropertyOneLineItem;
import com.besome.sketch.lib.ui.PropertyTwoLineItem;
import com.besome.sketch.lib.ui.StorageProgressBar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;

import a.a.a.GB;
import a.a.a.mB;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.databinding.ActivitySystemInfoBinding;
import sketchware.plus.utility.FileUtil;

public class SystemInfoActivity extends BaseAppCompatActivity {

    private ActivitySystemInfoBinding binding;
    private StorageProgressBar storageProgressBar;
    private TextView deviceSummaryStats;
    private TextView sketchwareStats;
    private TextView otherDeviceStats;
    private TextView freeStats;

    private int toolbarTapCount = 0;
    private long lastTapTime = 0;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);
        binding = ActivitySystemInfoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.setNavigationOnClickListener(Helper.getBackPressedClickListener(this));

        binding.toolbar.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastTapTime < 1000) {
                toolbarTapCount++;
            } else {
                toolbarTapCount = 1;
            }
            lastTapTime = now;

            if (toolbarTapCount < 5) {
                //Toast.makeText(this, "Tap " + (5 - toolbarTapCount) + " more time(s) to test crash", Toast.LENGTH_SHORT).show();
            } else {
                toolbarTapCount = 0;
                throw new RuntimeException("Test crash triggered via 5-tap gesture (Commit: " + sketchware.plus.BuildConfig.GIT_HASH + ")");
            }
        });

        addStorageInfoCard();

        addApiLevelInfo();
        addAndroidVersionNameInfo();
        addScreenResolutionInfo();
        addScreenDpiInfo();
        addModelNameInfo();
        addDeveloperOptionsShortcut();
    }

    private void addStorageInfoCard() {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(24, 16, 24, 16);
        card.setLayoutParams(cardParams);
        card.setRadius(24f);
        card.setElevation(2f);
        card.setCardBackgroundColor(MaterialColors.getColor(card, R.attr.colorSurfaceContainer, 0xFFE0E0E0));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 32, 32, 32);

        TextView title = new TextView(this);
        title.setText("Storage Usage");
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(MaterialColors.getColor(title, com.google.android.material.R.attr.colorOnSurface, 0xFF000000));
        layout.addView(title);

        deviceSummaryStats = new TextView(this);
        deviceSummaryStats.setText("Device Storage: Calculating...");
        deviceSummaryStats.setTextSize(13f);
        deviceSummaryStats.setSingleLine(true);
        deviceSummaryStats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        deviceSummaryStats.setTextColor(MaterialColors.getColor(deviceSummaryStats, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        deviceSummaryStats.setPadding(0, 12, 0, 16);
        layout.addView(deviceSummaryStats);

        storageProgressBar = new StorageProgressBar(this);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (18 * getResources().getDisplayMetrics().density)
        );
        progressParams.setMargins(0, 0, 0, 20);
        storageProgressBar.setLayoutParams(progressParams);
        layout.addView(storageProgressBar);

        int sketchwareColor = MaterialColors.getColor(this, R.attr.colorPrimary, 0xFF006493);
        int otherUsedColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondary, 0xFF78909C);
        int trackColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFFE0E0E0);
        storageProgressBar.setColors(trackColor, otherUsedColor, sketchwareColor);

        sketchwareStats = new TextView(this);
        sketchwareStats.setText(".sketchware Folder: Initializing scan...");
        sketchwareStats.setTextSize(13f);
        sketchwareStats.setSingleLine(true);
        sketchwareStats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sketchwareStats.setTypeface(null, android.graphics.Typeface.BOLD);
        sketchwareStats.setTextColor(MaterialColors.getColor(sketchwareStats, com.google.android.material.R.attr.colorOnSurface, 0xFF000000));
        sketchwareStats.setPadding(0, 4, 0, 8);
        sketchwareStats.setCompoundDrawablesWithIntrinsicBounds(createDotDrawable(sketchwareColor), null, null, null);
        sketchwareStats.setCompoundDrawablePadding((int) (10 * getResources().getDisplayMetrics().density));
        layout.addView(sketchwareStats);

        otherDeviceStats = new TextView(this);
        otherDeviceStats.setText("Other System & Apps: Calculating...");
        otherDeviceStats.setTextSize(13f);
        otherDeviceStats.setSingleLine(true);
        otherDeviceStats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        otherDeviceStats.setTextColor(MaterialColors.getColor(otherDeviceStats, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        otherDeviceStats.setPadding(0, 4, 0, 8);
        otherDeviceStats.setCompoundDrawablesWithIntrinsicBounds(createDotDrawable(otherUsedColor), null, null, null);
        otherDeviceStats.setCompoundDrawablePadding((int) (10 * getResources().getDisplayMetrics().density));
        layout.addView(otherDeviceStats);

        freeStats = new TextView(this);
        freeStats.setText("Free Storage: Calculating...");
        freeStats.setTextSize(13f);
        freeStats.setSingleLine(true);
        freeStats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        freeStats.setTextColor(MaterialColors.getColor(freeStats, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        freeStats.setPadding(0, 4, 0, 20);
        freeStats.setCompoundDrawablesWithIntrinsicBounds(createDotDrawable(trackColor), null, null, null);
        freeStats.setCompoundDrawablePadding((int) (10 * getResources().getDisplayMetrics().density));
        layout.addView(freeStats);

        // Clean Cache Button
        MaterialButton cleanButton = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cleanButton.setLayoutParams(btnParams);
        cleanButton.setText("Clean Cache");
        cleanButton.setOnClickListener(v -> showClearCacheConfirmationDialog());
        layout.addView(cleanButton);

        card.addView(layout);
        binding.content.addView(card, 0);

        loadStorageInfo();
    }

    private Drawable createDotDrawable(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        int size = (int) (10 * getResources().getDisplayMetrics().density);
        d.setSize(size, size);
        return d;
    }

    private String formatPercent(long value, long total) {
        if (total <= 0) return "0%";
        double pct = (value * 100.0) / total;
        if (pct > 0 && pct < 0.1) {
            return "<0.1%";
        } else if (pct < 10) {
            return new DecimalFormat("#,##0.#").format(pct) + "%";
        } else {
            return new DecimalFormat("#,##0").format(pct) + "%";
        }
    }

    private void updateStorageUI(long deviceTotal, long totalDeviceUsed, long deviceFree, long sketchwareSize, boolean isScanning, String scanningPath) {
        long otherUsed = Math.max(0, totalDeviceUsed - sketchwareSize);

        if (deviceSummaryStats != null) {
            deviceSummaryStats.setText("Device Storage: " + formatSize(totalDeviceUsed) + " used of " + formatSize(deviceTotal) + " (" + formatPercent(totalDeviceUsed, deviceTotal) + ")");
        }

        if (sketchwareStats != null) {
            if (isScanning && scanningPath != null) {
                sketchwareStats.setText(".sketchware Folder: Scanning " + scanningPath + "... (" + formatSize(sketchwareSize) + ")");
            } else {
                sketchwareStats.setText(".sketchware Folder: " + formatSize(sketchwareSize) + " (" + formatPercent(sketchwareSize, deviceTotal) + ")");
            }
        }

        if (otherDeviceStats != null) {
            otherDeviceStats.setText("Other System & Apps: " + formatSize(otherUsed) + " (" + formatPercent(otherUsed, deviceTotal) + ")");
        }

        if (freeStats != null) {
            freeStats.setText("Free Storage: " + formatSize(deviceFree) + " (" + formatPercent(deviceFree, deviceTotal) + ")");
        }

        if (storageProgressBar != null) {
            storageProgressBar.setStorageValues(deviceTotal, totalDeviceUsed, sketchwareSize);
        }
    }

    private void loadStorageInfo() {
        if (deviceSummaryStats != null) deviceSummaryStats.setText("Device Storage: Measuring storage capacity...");
        if (sketchwareStats != null) sketchwareStats.setText(".sketchware Folder: Initializing scan...");
        if (otherDeviceStats != null) otherDeviceStats.setText("Other System & Apps: Measuring...");
        if (freeStats != null) freeStats.setText("Free Storage: Measuring...");
        if (storageProgressBar != null) {
            storageProgressBar.setIndeterminate(true);
        }

        new Thread(() -> {
            long deviceTotal = 0;
            long deviceFree = 0;
            try {
                StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
                deviceTotal = stat.getTotalBytes();
                deviceFree = stat.getAvailableBytes();
            } catch (Exception ignored) {}

            final long finalDeviceTotal = deviceTotal;
            final long finalDeviceFree = deviceFree;
            final long initialDeviceUsed = Math.max(0, deviceTotal - deviceFree);

            runOnUiThread(() -> {
                updateStorageUI(finalDeviceTotal, initialDeviceUsed, finalDeviceFree, 0, true, "Initializing...");
            });

            long sketchwareSize = 0;
            try {
                File sketchwareDir = new File(FileUtil.getExternalStorageDir(), ".sketchware");
                long[] state = new long[]{0, System.currentTimeMillis()};
                sketchwareSize = getDirSizeWithProgress(sketchwareDir, sketchwareDir, state, finalDeviceTotal, initialDeviceUsed, finalDeviceFree);
            } catch (Exception ignored) {}

            final long finalSketchwareSize = sketchwareSize;

            runOnUiThread(() -> {
                updateStorageUI(finalDeviceTotal, initialDeviceUsed, finalDeviceFree, finalSketchwareSize, false, null);
            });
        }).start();
    }

    private void showClearCacheConfirmationDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Clear Sketchware Cache")
                .setMessage("This will clean temporary files, build bins, and download APK caches inside the .sketchware folder.\n\nYour projects, source code, blocks, and user files will NOT be affected.")
                .setPositiveButton("Clear", (dialog, which) -> clearSketchwareCache())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearSketchwareCache() {
        if (sketchwareStats != null) sketchwareStats.setText(".sketchware Folder: Cleaning cache...");
        new Thread(() -> {
            try {
                File sketchwareDir = new File(FileUtil.getExternalStorageDir(), ".sketchware");
                if (sketchwareDir.exists()) {
                    // 1. Clean .sketchware/temp/
                    runOnUiThread(() -> {
                        if (sketchwareStats != null) sketchwareStats.setText(".sketchware Folder: Cleaning temporary files (temp/)...");
                    });
                    File tempDir = new File(sketchwareDir, "temp");
                    deleteRecursive(tempDir);

                    // 2. Clean .sketchware/download/apk/
                    runOnUiThread(() -> {
                        if (sketchwareStats != null) sketchwareStats.setText(".sketchware Folder: Cleaning APK download cache (download/apk/)...");
                    });
                    File apkDir = new File(new File(sketchwareDir, "download"), "apk");
                    deleteRecursive(apkDir);

                    // 3. Clean bin / gen build folders inside mysc/<sc_id>/
                    File myscDir = new File(sketchwareDir, "mysc");
                    if (myscDir.exists() && myscDir.isDirectory()) {
                        File[] projects = myscDir.listFiles();
                        if (projects != null) {
                            for (File proj : projects) {
                                if (proj.isDirectory()) {
                                    final String projName = proj.getName();
                                    runOnUiThread(() -> {
                                        if (sketchwareStats != null) sketchwareStats.setText(".sketchware Folder: Cleaning build cache for project #" + projName + "...");
                                    });
                                    File binDir = new File(proj, "bin");
                                    deleteRecursive(binDir);
                                    File genDir = new File(proj, "gen");
                                    deleteRecursive(genDir);
                                }
                            }
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            runOnUiThread(() -> {
                Toast.makeText(this, "Sketchware cache cleared successfully!", Toast.LENGTH_SHORT).show();
                loadStorageInfo(); // Recalculate and update UI automatically
            });
        }).start();
    }

    private boolean isSymlink(File f) {
        try {
            File parent = f.getParentFile();
            File canon = parent == null ? f : new File(parent.getCanonicalFile(), f.getName());
            return !canon.getCanonicalFile().equals(canon.getAbsoluteFile());
        } catch (IOException e) {
            return true;
        }
    }

    private void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory() && !isSymlink(f)) {
            File[] children = f.listFiles();
            if (children != null) for (File c : children) deleteRecursive(c);
        }
        f.delete();
    }

    private long getDirSizeWithProgress(File dir, File baseDir, long[] state, long deviceTotal, long totalDeviceUsed, long deviceFree) {
        long size = 0;
        if (dir != null && dir.exists()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isDirectory()) {
                        String relativePath = baseDir != null ? baseDir.toPath().relativize(file.toPath()).toString().replace('\\', '/') : file.getName();
                        if (relativePath.length() > 22) {
                            relativePath = "..." + relativePath.substring(relativePath.length() - 19);
                        }
                        long now = System.currentTimeMillis();
                        if (now - state[1] > 80) { // Throttle UI updates to max once per ~80ms
                            state[1] = now;
                            long currentSize = state[0] + size;
                            final String displayPath = relativePath;
                            runOnUiThread(() -> {
                                updateStorageUI(deviceTotal, totalDeviceUsed, deviceFree, currentSize, true, displayPath);
                            });
                        }
                        size += getDirSizeWithProgress(file, baseDir, state, deviceTotal, totalDeviceUsed, deviceFree);
                    } else {
                        long length = file.length();
                        size += length;
                        state[0] += length;
                    }
                }
            }
        }
        return size;
    }

    private String formatSize(long sizeBytes) {
        if (sizeBytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(sizeBytes) / Math.log10(1024));
        return new DecimalFormat("#,##0.#").format(sizeBytes / Math.pow(1024, digitGroups)) + " " + units[digitGroups];
    }

    private void addInfo(int key, String name, String description) {
        PropertyTwoLineItem propertyTwoLineItem = new PropertyTwoLineItem(this);
        propertyTwoLineItem.setKey(key);
        propertyTwoLineItem.setName(name);
        propertyTwoLineItem.setDesc(description);
        binding.content.addView(propertyTwoLineItem);
    }

    private void addAndroidVersionNameInfo() {
        addInfo(1, Helper.getResString(R.string.system_information_title_android_version),
                GB.b() + "(" + VERSION.RELEASE + ")");
    }

    private void addApiLevelInfo() {
        addInfo(0, Helper.getResString(R.string.system_information_title_android_version),
                "API - " + VERSION.SDK_INT);
    }

    private void addDeveloperOptionsShortcut() {
        PropertyOneLineItem propertyOneLineItem = new PropertyOneLineItem(this);
        propertyOneLineItem.setKey(5);
        propertyOneLineItem.setName(Helper.getResString(R.string.system_information_developer_options));
        binding.content.addView(propertyOneLineItem);
        propertyOneLineItem.setOnClickListener(v -> {
            if (!mB.a()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
                    startActivity(intent);
                } catch (ActivityNotFoundException ignored) {
                }
            }
        });
    }

    private void addScreenDpiInfo() {
        float[] dpiXY = GB.b(this);
        addInfo(3, Helper.getResString(R.string.system_information_dpi), String.valueOf(dpiXY[0]));
    }

    private void addModelNameInfo() {
        addInfo(4, Helper.getResString(R.string.system_information_model_name), Build.MODEL);
    }

    private void addScreenResolutionInfo() {
        int[] widthHeight = GB.c(this);
        addInfo(2, Helper.getResString(R.string.system_information_system_resolution),
                widthHeight[0] + " x " + widthHeight[1]);
    }
}
