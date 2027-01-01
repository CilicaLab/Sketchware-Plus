package com.besome.sketch.design;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.BitmapFactory;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import a.a.a.Jx;
import a.a.a.ProjectBuilder;
import a.a.a.jC;
import a.a.a.kC;
import a.a.a.lC;
import a.a.a.wq;
import a.a.a.yB;
import a.a.a.yq;
import a.a.a.zy;
import mod.hey.studios.build.BuildSettings;
import mod.hey.studios.compiler.kotlin.KotlinCompilerBridge;
import mod.hey.studios.project.proguard.ProguardHandler;
import mod.hey.studios.project.stringfog.StringfogHandler;
import mod.jbk.build.BuildProgressReceiver;
import mod.jbk.build.BuiltInLibraries;
import mod.jbk.diagnostic.CompileErrorSaver;
import mod.jbk.diagnostic.MissingFileException;
import sketchware.plus.R;
import sketchware.plus.security.SecurityGuardHandler;
import sketchware.plus.utility.AppIconManager;
import sketchware.plus.utility.BuildStatsManager;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.FloatingBuildProgressManager;
import mod.jbk.util.LogUtil;

public class BuildService extends Service implements BuildProgressReceiver {

    public static final String ACTION_CANCEL_BUILD = "com.besome.sketch.design.ACTION_CANCEL_BUILD";
    private static final String CHANNEL_ID = "build_service_channel";
    private static final int NOTIFICATION_ID = 500;

    private final IBinder binder = new LocalBinder(this);
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private Future<?> currentTask;
    private NotificationManager notificationManager;

    private BuildProgressReceiver activityReceiver;
    private BuildResultListener resultListener;
    private boolean isBuilding = false;
    private boolean isStopping = false;
    private boolean canceled = false;

    public interface BuildResultListener {
        void onBuildSuccess();
        void onBuildCanceled();
        void onBuildError(String error);
        void onMissingFile(MissingFileException e);
    }

    public static class LocalBinder extends Binder {
        private final WeakReference<BuildService> serviceRef;

        public LocalBinder(BuildService service) {
            this.serviceRef = new WeakReference<>(service);
        }

        public BuildService getService() {
            return serviceRef.get();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_CANCEL_BUILD.equals(intent.getAction())) {
            cancelBuild();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        activityReceiver = null;
        resultListener = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        activityReceiver = null;
        resultListener = null;
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdownNow();
        }
    }

    @Override
    public void onTimeout(int startId) {
        super.onTimeout(startId);
        cancelBuild();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(startId);
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        super.onTimeout(startId, fgsType);
        onTimeout(startId);
    }

    public void setReceiver(BuildProgressReceiver receiver) {
        this.activityReceiver = receiver;
    }

    public void setResultListener(BuildResultListener listener) {
        this.resultListener = listener;
    }

    public boolean isBuilding() {
        return isBuilding;
    }

    public boolean isStopping() {
        return isStopping;
    }

    public void startBuild(String sc_id, yq q) {
        if (isBuilding || isStopping) return;

        isBuilding = true;
        canceled = false;
        isStopping = false;
        
        FloatingBuildProgressManager.getInstance(this).resetProgress();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, createNotification("Starting build...", 0, 20), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, createNotification("Starting build...", 0, 20));
        }
        
        currentTask = executorService.submit(() -> doBuild(sc_id, q));
    }

    private void doBuild(String sc_id, yq q) {
        long buildStartTime = System.currentTimeMillis();
        BuildStatsManager.clear();
        BuildStatsManager.setResult("Running");

        boolean hasError = false;
        ProjectBuilder builder = null;
        try {
            onProgress("Deleting temporary files...", 1);
            FileUtil.deleteFile(q.projectMyscPath);

            q.c(getApplicationContext());
            q.a();
            q.a(getApplicationContext(), wq.e("600"));
            
            HashMap<String, Object> projectInfo = lC.b(sc_id);
            if (yB.a(projectInfo, "custom_icon")) {
                q.aa(wq.e() + File.separator + sc_id + File.separator + "mipmaps");
                if (yB.a(projectInfo, "isIconAdaptive", false)) {
                    q.createLauncherIconXml("""
                            <?xml version="1.0" encoding="utf-8"?>
                            <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android" >
                            <background android:drawable="@mipmap/ic_launcher_background"/>
                            <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
                            </adaptive-icon>""");
                } else {
                    q.a(wq.e() + File.separator + sc_id + File.separator + "icon.png");
                }
            }

            onProgress("Generating source code...", 2);
            long start = System.currentTimeMillis();
            sketchware.plus.utility.ProjectResourceSyncManager.syncAll(sc_id);
            kC kC = jC.d(sc_id);
            kC.b(q.resDirectoryPath + File.separator + "drawable-xhdpi");
            kC = jC.d(sc_id);
            kC.c(q.resDirectoryPath + File.separator + "raw");
            kC = jC.d(sc_id);
            kC.a(q.assetsPath + File.separator + "fonts");

            builder = new ProjectBuilder(this, getApplicationContext(), q);

            var fileManager = jC.b(sc_id);
            var dataManager = jC.a(sc_id);
            var libraryManager = jC.c(sc_id);
            q.a(libraryManager, fileManager, dataManager);
            builder.buildBuiltInLibraryInformation();
            q.b(fileManager, dataManager, libraryManager, builder.getBuiltInLibraryManager());
            q.f();
            q.e();
            BuildStatsManager.recordStat("Source Generation", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            builder.maybeExtractAapt2();
            if (canceled || Thread.interrupted()) return;
            
            onProgress("Extracting built-in libraries...", 3);
            start = System.currentTimeMillis();
            BuiltInLibraries.extractCompileAssets(this);
            BuildStatsManager.recordStat("Lib Extraction", System.currentTimeMillis() - start);
            
            if (canceled || Thread.interrupted()) return;
            builder.compileResources();
            BuildStatsManager.recordStat("AAPT2", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress("Generating view binding...", 6);
            start = System.currentTimeMillis();
            if (canceled || Thread.interrupted()) return;
            builder.generateViewBinding();
            BuildStatsManager.recordStat("View Binding", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            start = System.currentTimeMillis();
            KotlinCompilerBridge.compileKotlinCodeIfPossible(this, builder);
            BuildStatsManager.recordStat("Kotlin Compilation", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress("Java is compiling...", 8);
            start = System.currentTimeMillis();
            if (canceled || Thread.interrupted()) return;
            builder.compileJavaCode();
            BuildStatsManager.recordStat("Java Compilation", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;
            new SecurityGuardHandler(sc_id).reportProgress(this, 11);

            start = System.currentTimeMillis();
            new StringfogHandler(sc_id).start(this, builder);
            BuildStatsManager.recordStat("Stringfog", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            start = System.currentTimeMillis();
            new ProguardHandler(sc_id).start(this, builder);
            BuildStatsManager.recordStat("Proguard/R8", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress(builder.getDxRunningText(), 15);
            start = System.currentTimeMillis();
            builder.createDexFilesFromClasses();
            BuildStatsManager.recordStat("Dexing", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress("Merging DEX files...", 16);
            start = System.currentTimeMillis();
            builder.getDexFilesReady();
            BuildStatsManager.recordStat("Dex Merging", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress("Building APK...", 18);
            start = System.currentTimeMillis();
            builder.buildApk();
            BuildStatsManager.recordStat("APK Building", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            onProgress("Signing APK...", 20);
            start = System.currentTimeMillis();
            builder.signDebugApk();
            BuildStatsManager.recordStat("APK Signing", System.currentTimeMillis() - start);

            if (canceled || Thread.interrupted()) return;

            BuildStatsManager.setResult("Success");
            isBuilding = false;
            if (resultListener != null) resultListener.onBuildSuccess();

        } catch (MissingFileException e) {
            hasError = true;
            BuildStatsManager.updateMemoryStats();
            BuildStatsManager.setResult("Failed (Missing File)");
            FloatingBuildProgressManager.getInstance(this).showBuildError("Missing file: " + e.getMissingFile().getName());
            if (resultListener != null) resultListener.onMissingFile(e);
        } catch (zy zy) {
            hasError = true;
            BuildStatsManager.updateMemoryStats();
            BuildStatsManager.setResult("Failed (Compiler)");
            String errMsg = zy.getMessage();
            FloatingBuildProgressManager.getInstance(this).showBuildError(errMsg != null && !errMsg.isEmpty() ? errMsg : "Compilation failed. Tap to view error.");
            if (resultListener != null) resultListener.onBuildError(zy.getMessage());
        } catch (Throwable tr) {
            hasError = true;
            BuildStatsManager.updateMemoryStats();
            BuildStatsManager.setResult("Failed (Internal Error)");
            LogUtil.e("BuildService", "Failed to build project", tr);
            FloatingBuildProgressManager.getInstance(this).showBuildError("Internal build error: " + tr.getMessage());
            if (resultListener != null) resultListener.onBuildError(Log.getStackTraceString(tr));
        } finally {
            isBuilding = false;
            isStopping = false;
            BuildStatsManager.setTotalTime(System.currentTimeMillis() - buildStartTime);
            
            if (!hasError && builder != null) {
                boolean warningsEnabled = !builder.build_settings.getValue(
                        BuildSettings.SETTING_NO_WARNINGS,
                        BuildSettings.SETTING_GENERIC_VALUE_TRUE
                ).equals(BuildSettings.SETTING_GENERIC_VALUE_TRUE);

                if (warningsEnabled) {
                    StringBuilder warnings = new StringBuilder();
                    String javaOut = builder.lastJavaCompilerOutput;
                    String kotlinOut = builder.lastKotlinCompilerOutput;
                    if (javaOut != null && !javaOut.trim().isEmpty()) {
                        warnings.append(javaOut);
                    }
                    if (kotlinOut != null && !kotlinOut.trim().isEmpty()) {
                        if (warnings.length() > 0) warnings.append("\n");
                        warnings.append(kotlinOut);
                    }
                    String warningsText = warnings.toString().trim();
                    if (!warningsText.isEmpty()) {
                        new CompileErrorSaver(sc_id).writeLogsToFile(warningsText);
                    } else {
                        new CompileErrorSaver(sc_id).deleteSavedLogs();
                    }
                } else {
                    new CompileErrorSaver(sc_id).deleteSavedLogs();
                }
            }

            if (canceled && resultListener != null) {
                resultListener.onBuildCanceled();
                FloatingBuildProgressManager.getInstance(this).dismissOverlay();
            } else if (!hasError) {
                FloatingBuildProgressManager.getInstance(this).dismissOverlay();
            }

            stopForeground(true);
            stopSelf();
        }
    }

    @Override
    public void onProgress(String progress, int step) {
        if (canceled) return;
        
        notificationManager.notify(NOTIFICATION_ID, createNotification(progress, step, 20));
        
        if (activityReceiver != null) {
            activityReceiver.onProgress(progress, step);
        }

        if (FloatingBuildProgressManager.isFeatureEnabled(this)) {
            FloatingBuildProgressManager.getInstance(this).updateProgress(progress, step);
        }
    }

    public void cancelBuild() {
        if (canceled || isStopping) return;
        canceled = true;
        isStopping = true;
        if (currentTask != null) {
            currentTask.cancel(true);
        }
        BuildStatsManager.setResult("Canceled");
    }

    private Notification createNotification(String content, int progress, int max) {
        Intent cancelIntent = new Intent(this, BuildService.class);
        cancelIntent.setAction(ACTION_CANCEL_BUILD);
        PendingIntent pendingCancelIntent = PendingIntent.getService(this, 0, cancelIntent, PendingIntent.FLAG_IMMUTABLE);

        int iconRes = AppIconManager.ICON_DRAWABLES[AppIconManager.getSelectedIcon(this)];

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(iconRes)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), iconRes))
                .setContentTitle("Building project")
                .setContentText(content)
                .setOngoing(true)
                .setProgress(max, progress, progress == 0)
                .addAction(R.drawable.ic_cancel_white_96dp, "Cancel build", pendingCancelIntent)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Build Service", NotificationManager.IMPORTANCE_LOW);
            notificationManager.createNotificationChannel(channel);
        }
    }
}
