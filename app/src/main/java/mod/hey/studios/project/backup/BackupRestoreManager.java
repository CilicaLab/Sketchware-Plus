package mod.hey.studios.project.backup;

import android.app.Activity;
import android.view.LayoutInflater;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.jetbrains.annotations.NotNull;

import androidx.annotation.NonNull;
import java.io.File;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;

import a.a.a.lC;
import sketchware.plus.filepicker.FilePickerCallback;
import sketchware.plus.filepicker.FilePickerDialogFragment;
import sketchware.plus.filepicker.FilePickerOptions;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.activities.main.fragments.projects.ProjectsFragment;
import sketchware.plus.databinding.ProgressMsgBoxBinding;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;

public class BackupRestoreManager {

    private final Activity act;

    // Needed to refresh the project list after restoring
    private ProjectsFragment projectsFragment;

    private HashMap<Integer, Boolean> backupDialogStates;

    public BackupRestoreManager(Activity act) {
        this.act = act;
    }

    public BackupRestoreManager(Activity act, ProjectsFragment projectsFragment) {
        this.act = act;
        this.projectsFragment = projectsFragment;
    }

    public static String getRestoreIntegratedLocalLibrariesMessage(boolean restoringMultipleBackups, int currentRestoringIndex, int totalAmountOfBackups, String filename) {
        if (!restoringMultipleBackups) {
            return "Looks like the backup file you selected contains some Local libraries. Do you want to copy them to your local_libs directory (if they do not already exist)?";
        } else {
            return "Looks like backup file " + filename + " (" + (currentRestoringIndex + 1) + " out of " + totalAmountOfBackups + ") contains some Local libraries. Do you want to copy them to your local_libs directory (if they do not already exist)?";
        }
    }

    public void backup(String sc_id, String project_name) {
        final String localLibrariesTag = "local libraries";
        final String customBlocksTag = "Custom Blocks";
        backupDialogStates = new HashMap<>();
        backupDialogStates.put(0, false);
        backupDialogStates.put(1, false);

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(act);
        dialog.setIcon(R.drawable.ic_backup);
        dialog.setTitle("Backup Options");

        LinearLayout checkboxContainer = new LinearLayout(act);
        checkboxContainer.setOrientation(LinearLayout.VERTICAL);
        checkboxContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT));
        int dip = (int) SketchwareUtil.getDip(8);
        checkboxContainer.setPadding(dip, dip, dip, dip);

        CompoundButton.OnCheckedChangeListener listener = (buttonView, isChecked) -> {
            int index;
            Object tag = buttonView.getTag();
            if (tag instanceof String) {
                switch ((String) tag) {
                    case localLibrariesTag:
                        index = 0;
                        break;

                    case customBlocksTag:
                        index = 1;
                        break;

                    default:
                        return;
                }
                backupDialogStates.put(index, isChecked);
            }
        };

        CheckBox includeLocalLibraries = new CheckBox(act);
        includeLocalLibraries.setTag(localLibrariesTag);
        includeLocalLibraries.setText("Include used Local libraries");
        includeLocalLibraries.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        includeLocalLibraries.setOnCheckedChangeListener(listener);
        checkboxContainer.addView(includeLocalLibraries);

        CheckBox includeUsedCustomBlocks = new CheckBox(act);
        includeUsedCustomBlocks.setTag(customBlocksTag);
        includeUsedCustomBlocks.setText("Include used Custom Blocks");
        includeUsedCustomBlocks.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        includeUsedCustomBlocks.setOnCheckedChangeListener(listener);
        checkboxContainer.addView(includeUsedCustomBlocks);

        dialog.setView(checkboxContainer);
        dialog.setPositiveButton("Back up", (v, which) -> {
            v.dismiss();
            doBackup(sc_id, project_name);
        });
        dialog.setNegativeButton(Helper.getResString(R.string.common_word_cancel), null);
        dialog.show();
    }

    private void doBackup(String sc_id, String project_name) {
        new BackupAsyncTask(new WeakReference<>(act), sc_id, project_name, backupDialogStates)
                .execute("");
    }

    /*** Restore ***/

    public void restore() {
        FilePickerOptions options = new FilePickerOptions();
        options.setMultipleSelection(false);
        options.setExtensions(new String[]{BackupFactory.EXTENSION});
        options.setTitle("Select backup to restore (" + BackupFactory.EXTENSION + ")");

        FilePickerCallback callback = new FilePickerCallback() {
            @Override
            public void onFilesSelected(@NonNull List<? extends File> files) {
                for (int i = 0; i < files.size(); i++) {
                    String backupFilePath = files.get(i).getAbsolutePath();

                    if (BackupFactory.zipContainsFile(backupFilePath, "local_libs")) {
                        boolean restoringMultipleBackups = files.size() > 1;

                        new MaterialAlertDialogBuilder(act)
                                .setTitle("Warning")
                                .setMessage(getRestoreIntegratedLocalLibrariesMessage(restoringMultipleBackups, i, files.size(),
                                        FileUtil.getFileNameNoExtension(backupFilePath)))
                                .setPositiveButton("Copy", (dialog, which) -> doRestore(backupFilePath, true))
                                .setNegativeButton("Don't copy", (dialog, which) -> doRestore(backupFilePath, false))
                                .setNeutralButton(R.string.common_word_cancel, null)
                                .show();

                    } else {
                        doRestore(backupFilePath, false);
                    }
                }
            }

            @Override
            public void onFileSelected(@NonNull File file) {
                // Not used
            }
        };

        new FilePickerDialogFragment(options, callback).show(projectsFragment.getChildFragmentManager(), "file_picker");
    }

    public void doRestore(String file, boolean restoreLocalLibs) {
        doRestore(file, restoreLocalLibs, false);
    }

    public void doRestore(String file, boolean restoreLocalLibs, boolean forceRestore) {
        new RestoreAsyncTask(new WeakReference<>(act), file, restoreLocalLibs, forceRestore, projectsFragment).execute("");
    }

    public static class BackupProgress {
        public final int percent;
        public final String message;

        public BackupProgress(int percent, String message) {
            this.percent = percent;
            this.message = message;
        }
    }

    private static class BackupAsyncTask {
        private static final java.util.concurrent.ExecutorService EXECUTOR = java.util.concurrent.Executors.newSingleThreadExecutor();
        private static final android.os.Handler MAIN_HANDLER = new android.os.Handler(android.os.Looper.getMainLooper());

        private final String sc_id;
        private final String project_name;
        private final HashMap<Integer, Boolean> options;
        private final WeakReference<Activity> activityWeakReference;
        private BackupFactory bm;
        private AlertDialog dlg;
        private ProgressMsgBoxBinding loadingDialogBinding;

        BackupAsyncTask(WeakReference<Activity> activityWeakReference, String sc_id, String project_name, HashMap<Integer, Boolean> options) {
            this.activityWeakReference = activityWeakReference;
            this.sc_id = sc_id;
            this.project_name = project_name;
            this.options = options;
        }

        public void execute(String... params) {
            onPreExecute();
            EXECUTOR.execute(() -> {
                doInBackground();
                MAIN_HANDLER.post(this::onPostExecute);
            });
        }

        private void onPreExecute() {
            Activity activity = activityWeakReference.get();
            if (activity == null || activity.isFinishing()) return;

            loadingDialogBinding = ProgressMsgBoxBinding.inflate(LayoutInflater.from(activity));
            loadingDialogBinding.tvProgress.setText("Initializing backup...");
            if (loadingDialogBinding.tvPercent != null) {
                loadingDialogBinding.tvPercent.setText("0%");
            }
            if (loadingDialogBinding.linearProgressBar != null) {
                loadingDialogBinding.linearProgressBar.setIndeterminate(false);
                loadingDialogBinding.linearProgressBar.setMax(100);
                loadingDialogBinding.linearProgressBar.setProgress(0);
            }
            if (loadingDialogBinding.progressBar != null) {
                loadingDialogBinding.progressBar.setIndeterminate(false);
                loadingDialogBinding.progressBar.setMax(100);
                loadingDialogBinding.progressBar.setProgress(0);
            }
            dlg = new MaterialAlertDialogBuilder(activity)
                    .setTitle("Backing up Project")
                    .setCancelable(false)
                    .setView(loadingDialogBinding.getRoot())
                    .create();
            dlg.show();
        }

        private void doInBackground() {
            bm = new BackupFactory(sc_id);
            bm.setBackupLocalLibs(options.get(0));
            bm.setBackupCustomBlocks(options.get(1));
            bm.setProgressListener((progressPercent, currentTask) ->
                    MAIN_HANDLER.post(() -> onProgressUpdate(new BackupProgress(progressPercent, currentTask))));

            bm.backup(activityWeakReference.get(), project_name);
        }

        private void onProgressUpdate(BackupProgress progress) {
            if (progress != null && loadingDialogBinding != null) {
                loadingDialogBinding.tvProgress.setText(progress.message);
                if (loadingDialogBinding.tvPercent != null) {
                    loadingDialogBinding.tvPercent.setText(progress.percent + "%");
                }
                if (loadingDialogBinding.linearProgressBar != null) {
                    loadingDialogBinding.linearProgressBar.setIndeterminate(false);
                    loadingDialogBinding.linearProgressBar.setProgress(progress.percent);
                }
                if (loadingDialogBinding.progressBar != null) {
                    loadingDialogBinding.progressBar.setIndeterminate(false);
                    loadingDialogBinding.progressBar.setProgress(progress.percent);
                }
            }
        }

        private void onPostExecute() {
            if (dlg != null && dlg.isShowing()) {
                dlg.dismiss();
            }

            if (bm.getOutFile() != null) {
                SketchwareUtil.toast("Successfully created backup to: " + bm.getOutFile().getAbsolutePath());
            } else {
                SketchwareUtil.toastError("Error: " + bm.error, Toast.LENGTH_LONG);
            }
        }
    }

    private static class RestoreAsyncTask {
        private static final java.util.concurrent.ExecutorService EXECUTOR = java.util.concurrent.Executors.newSingleThreadExecutor();
        private static final android.os.Handler MAIN_HANDLER = new android.os.Handler(android.os.Looper.getMainLooper());

        private final WeakReference<Activity> activityWeakReference;
        private final String file;
        private final ProjectsFragment projectsFragment;
        private final boolean restoreLocalLibs;
        private final boolean forceRestore;
        private BackupFactory bm;
        private AlertDialog dlg;
        private ProgressMsgBoxBinding loadingDialogBinding;
        private boolean error = false;

        RestoreAsyncTask(WeakReference<Activity> activityWeakReference, String file, boolean restoreLocalLibraries, ProjectsFragment projectsFragment) {
            this(activityWeakReference, file, restoreLocalLibraries, false, projectsFragment);
        }

        RestoreAsyncTask(WeakReference<Activity> activityWeakReference, String file, boolean restoreLocalLibraries, boolean forceRestore, ProjectsFragment projectsFragment) {
            this.activityWeakReference = activityWeakReference;
            this.file = file;
            this.projectsFragment = projectsFragment;
            this.restoreLocalLibs = restoreLocalLibraries;
            this.forceRestore = forceRestore;
        }

        public void execute(String... params) {
            onPreExecute();
            EXECUTOR.execute(() -> {
                doInBackground();
                MAIN_HANDLER.post(this::onPostExecute);
            });
        }

        private void onPreExecute() {
            Activity activity = activityWeakReference.get();
            if (activity == null || activity.isFinishing()) return;

            loadingDialogBinding = ProgressMsgBoxBinding.inflate(LayoutInflater.from(activity));
            loadingDialogBinding.tvProgress.setText(forceRestore ? "Initializing force restore..." : "Initializing restore...");
            if (loadingDialogBinding.tvPercent != null) {
                loadingDialogBinding.tvPercent.setText("0%");
            }
            if (loadingDialogBinding.linearProgressBar != null) {
                loadingDialogBinding.linearProgressBar.setIndeterminate(false);
                loadingDialogBinding.linearProgressBar.setMax(100);
                loadingDialogBinding.linearProgressBar.setProgress(0);
            }
            if (loadingDialogBinding.progressBar != null) {
                loadingDialogBinding.progressBar.setIndeterminate(false);
                loadingDialogBinding.progressBar.setMax(100);
                loadingDialogBinding.progressBar.setProgress(0);
            }
            dlg = new MaterialAlertDialogBuilder(activity)
                    .setTitle(forceRestore ? "Force Restoring Project" : "Restoring Project")
                    .setCancelable(false)
                    .setView(loadingDialogBinding.getRoot())
                    .create();
            dlg.show();
        }

        private void doInBackground() {
            bm = new BackupFactory(lC.b());
            bm.setBackupLocalLibs(restoreLocalLibs);
            bm.setProgressListener((progressPercent, currentTask) ->
                    MAIN_HANDLER.post(() -> onProgressUpdate(new BackupProgress(progressPercent, currentTask))));

            try {
                bm.restore(new File(file), forceRestore);
            } catch (Exception e) {
                bm.error = e.getMessage();
                error = true;
            }
        }

        private void onProgressUpdate(BackupProgress progress) {
            if (progress != null && loadingDialogBinding != null) {
                loadingDialogBinding.tvProgress.setText(progress.message);
                if (loadingDialogBinding.tvPercent != null) {
                    loadingDialogBinding.tvPercent.setText(progress.percent + "%");
                }
                if (loadingDialogBinding.linearProgressBar != null) {
                    loadingDialogBinding.linearProgressBar.setIndeterminate(false);
                    loadingDialogBinding.linearProgressBar.setProgress(progress.percent);
                }
                if (loadingDialogBinding.progressBar != null) {
                    loadingDialogBinding.progressBar.setIndeterminate(false);
                    loadingDialogBinding.progressBar.setProgress(progress.percent);
                }
            }
        }

        private void onPostExecute() {
            if (dlg != null && dlg.isShowing()) {
                dlg.dismiss();
            }

            Activity activity = activityWeakReference.get();
            if (activity == null || activity.isFinishing()) {
                return;
            }

            if (!bm.isRestoreSuccess() || error) {
                String failureReason = (bm.getError() != null && !bm.getError().isEmpty())
                        ? bm.getError()
                        : "Unknown error occurred during restore.";

                if (!forceRestore) {
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle("Restore Failed")
                            .setMessage("Failed to restore project.\n\nReason: " + failureReason
                                    + "\n\nWould you like to force restore? Note: The restored project could be corrupted or missing data.")
                            .setPositiveButton("Force restore", (dialog, which) ->
                                    new RestoreAsyncTask(activityWeakReference, file, restoreLocalLibs, true, projectsFragment).execute(""))
                            .setNegativeButton(Helper.getResString(R.string.common_word_cancel), null)
                            .show();
                } else {
                    new MaterialAlertDialogBuilder(activity)
                            .setTitle("Force Restore Failed")
                            .setMessage("Force restore failed as well.\n\nReason: " + failureReason)
                            .setPositiveButton(Helper.getResString(R.string.common_word_ok), null)
                            .show();
                }
            } else {
                if (projectsFragment != null) {
                    projectsFragment.refreshProjectsList();
                }
                if (forceRestore) {
                    if (bm.getError() != null && !bm.getError().isEmpty()) {
                        new MaterialAlertDialogBuilder(activity)
                                .setTitle("Project Restored with Warnings")
                                .setMessage("Project was force-restored, but some warnings were reported:\n\n"
                                        + bm.getError()
                                        + "\n\nNote: The restored project could be corrupted or incomplete.")
                                .setPositiveButton(Helper.getResString(R.string.common_word_ok), null)
                                .show();
                    } else {
                        new MaterialAlertDialogBuilder(activity)
                                .setTitle("Project Force Restored")
                                .setMessage("Project was force restored successfully.\n\nNote: The project could be corrupted or missing some original data.")
                                .setPositiveButton(Helper.getResString(R.string.common_word_ok), null)
                                .show();
                    }
                } else {
                    if (projectsFragment != null) {
                        SketchwareUtil.toast("Restored successfully");
                    } else {
                        SketchwareUtil.toast("Restored successfully. Refresh to see the project", Toast.LENGTH_LONG);
                    }
                }
            }
        }
    }
}
