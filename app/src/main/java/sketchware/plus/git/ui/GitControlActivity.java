package sketchware.plus.git.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sketchware.plus.R;
import sketchware.plus.git.GitHubApiClient;
import sketchware.plus.git.JGitEngine;
import sketchware.plus.git.SketchwareGitSync;

/**
 * Clean Material 3 Workspace Activity focused on file changes, staging, committing, and rollbacks.
 * Remote sync, branch management, and history logs are offloaded to {@link GitToolsActivity}.
 */
public class GitControlActivity extends AppCompatActivity {

    public static final String EXTRA_SC_ID = "sc_id";
    public static final String EXTRA_PROJECT_NAME = "project_name";
    private static final String PREF_REMOTE_URL_PREFIX = "git_remote_url_";

    private String scId;
    private String projectName;
    private File repoDir;
    private ExecutorService executor;
    private Handler mainHandler;

    private TextView tvRepoStatus;
    private TextView tvCurrentBranch;
    private TextView tvFilesBadge;
    private TextView tvFilesHeader;
    private ListView lvChangedFiles;
    private EditText etCommitMessage;

    private MaterialButton btnCommit;
    private MaterialButton btnOpenTools;

    private MaterialButton btnSelectAll;
    private MaterialButton btnDeselectAll;
    private MaterialButton btnRollbackSelected;
    private MaterialButton btnReset;
    private MaterialButton btnRefresh;
    private MaterialButton btnInitGit;

    private ProgressBar progressBar;
    private LinearLayout layoutWorkspace;

    private final List<JGitEngine.GitFileStatus> changedFiles = new ArrayList<>();
    private GitFileAdapter fileAdapter;

    public static void start(Context context, String scId, String projectName) {
        if (context == null || TextUtils.isEmpty(scId)) return;
        Intent intent = new Intent(context, GitControlActivity.class);
        intent.putExtra(EXTRA_SC_ID, scId);
        intent.putExtra(EXTRA_PROJECT_NAME, projectName != null ? projectName : scId);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        if (intent != null) {
            scId = intent.getStringExtra(EXTRA_SC_ID);
            projectName = intent.getStringExtra(EXTRA_PROJECT_NAME);
        }

        if (TextUtils.isEmpty(scId)) {
            Toast.makeText(this, "Error: Invalid project ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        repoDir = SketchwareGitSync.getGitRepoDir(scId);
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // M3 Top App Bar
        AppBarLayout appBarLayout = new AppBarLayout(this);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("Git Workspace - " + (projectName != null ? projectName : scId));
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
        appBarLayout.addView(toolbar);
        root.addView(appBarLayout);

        ScrollView scrollView = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(32, 24, 32, 32);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        content.addView(progressBar);

        // 1. Overview Header Card (Material 3)
        MaterialCardView cardOverview = new MaterialCardView(this);
        cardOverview.setCardElevation(0);
        cardOverview.setStrokeWidth(2);
        cardOverview.setUseCompatPadding(true);

        LinearLayout innerOverview = new LinearLayout(this);
        innerOverview.setOrientation(LinearLayout.VERTICAL);
        innerOverview.setPadding(32, 24, 32, 24);

        LinearLayout rowBranchInfo = new LinearLayout(this);
        rowBranchInfo.setOrientation(LinearLayout.HORIZONTAL);
        rowBranchInfo.setGravity(Gravity.CENTER_VERTICAL);

        tvCurrentBranch = new TextView(this);
        tvCurrentBranch.setTextSize(16);
        tvCurrentBranch.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams pBranch = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvCurrentBranch.setLayoutParams(pBranch);
        rowBranchInfo.addView(tvCurrentBranch);

        tvFilesBadge = new TextView(this);
        tvFilesBadge.setTextSize(12);
        tvFilesBadge.setTypeface(null, Typeface.BOLD);
        tvFilesBadge.setPadding(16, 6, 16, 6);
        rowBranchInfo.addView(tvFilesBadge);

        innerOverview.addView(rowBranchInfo);

        tvRepoStatus = new TextView(this);
        tvRepoStatus.setTextSize(13);
        tvRepoStatus.setPadding(0, 12, 0, 0);
        innerOverview.addView(tvRepoStatus);

        cardOverview.addView(innerOverview);
        content.addView(cardOverview);

        btnInitGit = new MaterialButton(this);
        btnInitGit.setText("Enable / Initialize Git");
        btnInitGit.setIconResource(R.drawable.ic_github);
        content.addView(btnInitGit);

        layoutWorkspace = new LinearLayout(this);
        layoutWorkspace.setOrientation(LinearLayout.VERTICAL);

        // 2. Commit Message Card (Material 3)
        MaterialCardView cardCommit = new MaterialCardView(this);
        cardCommit.setCardElevation(0);
        cardCommit.setStrokeWidth(2);
        cardCommit.setUseCompatPadding(true);

        LinearLayout innerCommit = new LinearLayout(this);
        innerCommit.setOrientation(LinearLayout.VERTICAL);
        innerCommit.setPadding(32, 24, 32, 24);

        TextInputLayout tilCommit = new TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle);
        tilCommit.setHint("Commit Message (e.g. Added login screen)");
        tilCommit.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        tilCommit.setBoxCornerRadii(16, 16, 16, 16);
        tilCommit.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        tilCommit.setHelperText("Provide a concise description of your changes");

        etCommitMessage = new EditText(this);
        etCommitMessage.setBackground(null);
        etCommitMessage.setMinLines(2);
        etCommitMessage.setMaxLines(4);
        etCommitMessage.setGravity(Gravity.TOP | Gravity.START);
        etCommitMessage.setTextSize(14);
        tilCommit.addView(etCommitMessage);
        innerCommit.addView(tilCommit);

        btnCommit = new MaterialButton(this);
        btnCommit.setText("Commit Selected Changes");
        LinearLayout.LayoutParams btnCommitParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnCommitParams.setMargins(0, 16, 0, 0);
        btnCommit.setLayoutParams(btnCommitParams);
        innerCommit.addView(btnCommit);

        cardCommit.addView(innerCommit);
        layoutWorkspace.addView(cardCommit);

        // 3. Working Tree Changes Card with Checkboxes & Rollback (Material 3)
        MaterialCardView cardChanges = new MaterialCardView(this);
        cardChanges.setCardElevation(0);
        cardChanges.setStrokeWidth(2);
        cardChanges.setUseCompatPadding(true);

        LinearLayout innerChanges = new LinearLayout(this);
        innerChanges.setOrientation(LinearLayout.VERTICAL);
        innerChanges.setPadding(32, 24, 32, 24);

        tvFilesHeader = new TextView(this);
        tvFilesHeader.setText("Modified Files (Select files to commit):");
        tvFilesHeader.setPadding(0, 0, 0, 8);
        innerChanges.addView(tvFilesHeader);

        // Selection Actions Row
        LinearLayout rowSelect = new LinearLayout(this);
        rowSelect.setOrientation(LinearLayout.HORIZONTAL);
        rowSelect.setPadding(0, 0, 0, 8);

        btnSelectAll = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnSelectAll.setText("Select All");
        btnSelectAll.setTextSize(11);
        LinearLayout.LayoutParams ps1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ps1.setMarginEnd(8);
        btnSelectAll.setLayoutParams(ps1);
        rowSelect.addView(btnSelectAll);

        btnDeselectAll = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnDeselectAll.setText("Deselect All");
        btnDeselectAll.setTextSize(11);
        LinearLayout.LayoutParams ps2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnDeselectAll.setLayoutParams(ps2);
        rowSelect.addView(btnDeselectAll);

        innerChanges.addView(rowSelect);

        lvChangedFiles = new ListView(this);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 450);
        lvChangedFiles.setLayoutParams(listParams);
        innerChanges.addView(lvChangedFiles);

        LinearLayout rowRollback = new LinearLayout(this);
        rowRollback.setOrientation(LinearLayout.HORIZONTAL);
        rowRollback.setPadding(0, 12, 0, 0);

        btnRollbackSelected = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnRollbackSelected.setText("Rollback Selected");
        LinearLayout.LayoutParams pr1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pr1.setMarginEnd(8);
        btnRollbackSelected.setLayoutParams(pr1);
        rowRollback.addView(btnRollbackSelected);

        btnReset = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnReset.setText("Discard All (Reset)");
        LinearLayout.LayoutParams pr2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnReset.setLayoutParams(pr2);
        rowRollback.addView(btnReset);

        innerChanges.addView(rowRollback);

        btnRefresh = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnRefresh.setText("Refresh Workspace");
        btnRefresh.setIconResource(R.drawable.ic_mtrl_refresh);
        LinearLayout.LayoutParams pr3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pr3.setMargins(0, 12, 0, 0);
        btnRefresh.setLayoutParams(pr3);
        innerChanges.addView(btnRefresh);

        cardChanges.addView(innerChanges);
        layoutWorkspace.addView(cardChanges);

        // 4. Git Tools & Remote Navigation Card (Material 3)
        MaterialCardView cardToolsNav = new MaterialCardView(this);
        cardToolsNav.setCardElevation(0);
        cardToolsNav.setStrokeWidth(2);
        cardToolsNav.setUseCompatPadding(true);

        LinearLayout innerToolsNav = new LinearLayout(this);
        innerToolsNav.setOrientation(LinearLayout.VERTICAL);
        innerToolsNav.setPadding(32, 24, 32, 24);

        TextView tvToolsNavHeader = new TextView(this);
        tvToolsNavHeader.setText("Remote Sync, Branches & History:");
        tvToolsNavHeader.setPadding(0, 0, 0, 12);
        innerToolsNav.addView(tvToolsNavHeader);

        btnOpenTools = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnOpenTools.setText("Git Tools, Remote & Branches →");
        btnOpenTools.setIconResource(R.drawable.ic_github);
        LinearLayout.LayoutParams pNav = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnOpenTools.setLayoutParams(pNav);
        innerToolsNav.addView(btnOpenTools);

        cardToolsNav.addView(innerToolsNav);
        layoutWorkspace.addView(cardToolsNav);

        content.addView(layoutWorkspace);

        scrollView.addView(content);
        root.addView(scrollView);

        setContentView(root);

        fileAdapter = new GitFileAdapter(this, changedFiles);
        lvChangedFiles.setAdapter(fileAdapter);

        lvChangedFiles.setOnItemClickListener((parent, view, position, id) -> {
            if (position < changedFiles.size()) {
                JGitEngine.GitFileStatus status = changedFiles.get(position);
                GitDiffViewerDialog.show(GitControlActivity.this, scId, status.path, status.statusType);
            }
        });

        btnInitGit.setOnClickListener(v -> initGit());
        btnCommit.setOnClickListener(v -> doCommit());
        btnSelectAll.setOnClickListener(v -> selectAllFiles(true));
        btnDeselectAll.setOnClickListener(v -> selectAllFiles(false));
        btnRollbackSelected.setOnClickListener(v -> doRollbackSelected());
        btnReset.setOnClickListener(v -> doResetHard());
        btnRefresh.setOnClickListener(v -> {
            Toast.makeText(GitControlActivity.this, "Refreshing Git workspace...", Toast.LENGTH_SHORT).show();
            triggerPreCommitSyncAndLoadStatus();
        });
        btnOpenTools.setOnClickListener(v -> GitToolsActivity.start(GitControlActivity.this, scId, projectName));

        triggerPreCommitSyncAndLoadStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        triggerPreCommitSyncAndLoadStatus();
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        android.view.MenuItem refreshItem = menu.add(android.view.Menu.NONE, 1001, android.view.Menu.NONE, "Refresh");
        refreshItem.setIcon(R.drawable.ic_mtrl_refresh);
        refreshItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);

        android.view.MenuItem toolsItem = menu.add(android.view.Menu.NONE, 1002, android.view.Menu.NONE, "Tools & Remote");
        toolsItem.setIcon(R.drawable.ic_github);
        toolsItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == 1001) {
            Toast.makeText(this, "Refreshing Git workspace...", Toast.LENGTH_SHORT).show();
            triggerPreCommitSyncAndLoadStatus();
            return true;
        } else if (item.getItemId() == 1002) {
            GitToolsActivity.start(GitControlActivity.this, scId, projectName);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private String getSavedRemoteUrl() {
        SharedPreferences pref = getSharedPreferences("sketchware_git_prefs", Context.MODE_PRIVATE);
        return pref.getString(PREF_REMOTE_URL_PREFIX + scId, "");
    }

    private void saveRemoteUrl(String url) {
        SharedPreferences pref = getSharedPreferences("sketchware_git_prefs", Context.MODE_PRIVATE);
        pref.edit().putString(PREF_REMOTE_URL_PREFIX + scId, url).apply();
    }

    private void triggerPreCommitSyncAndLoadStatus() {
        setLoading(true, "Syncing project files to Git repository...");
        executor.execute(() -> {
            SketchwareGitSync.syncProjectToGitWorkingDir(GitControlActivity.this, scId);
            mainHandler.post(() -> {
                setLoading(false, null);
                loadGitRepoState();
            });
        });
    }

    private void loadGitRepoState() {
        boolean initialized = JGitEngine.isGitRepository(repoDir);
        if (!initialized) {
            tvRepoStatus.setText("Git is not initialized for this project.");
            tvCurrentBranch.setText("");
            if (tvFilesBadge != null) tvFilesBadge.setVisibility(View.GONE);
            btnInitGit.setVisibility(View.VISIBLE);
            layoutWorkspace.setVisibility(View.GONE);
            return;
        }

        btnInitGit.setVisibility(View.GONE);
        layoutWorkspace.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                List<JGitEngine.GitFileStatus> statusList = JGitEngine.getStatus(repoDir);
                List<String> branches = JGitEngine.getBranches(repoDir);
                String currentBranch = branches.isEmpty() ? "main" : JGitEngine.getCurrentBranch(repoDir);
                String remoteUrl = getSavedRemoteUrl();
                int modifiedCount = statusList != null ? statusList.size() : 0;

                mainHandler.post(() -> {
                    changedFiles.clear();
                    if (statusList != null) {
                        changedFiles.addAll(statusList);
                    }

                    fileAdapter.notifyDataSetChanged();
                    updateSelectionSummary();

                    tvCurrentBranch.setText("Branch: " + currentBranch);

                    if (tvFilesBadge != null) {
                        tvFilesBadge.setVisibility(View.VISIBLE);
                        tvFilesBadge.setText(modifiedCount == 0 ? "Clean Workspace" : (modifiedCount + (modifiedCount == 1 ? " Modified File" : " Modified Files")));
                        tvFilesBadge.setTextColor(modifiedCount == 0 ? 0xFF2E7D32 : 0xFF1565C0);
                    }

                    if (TextUtils.isEmpty(remoteUrl)) {
                        tvRepoStatus.setText("Remote: Not connected");
                        tvRepoStatus.setTextColor(0xFF757575);
                    } else {
                        tvRepoStatus.setText("Remote: " + remoteUrl);
                        tvRepoStatus.setTextColor(0xFF2E7D32);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(GitControlActivity.this, "Error reading status: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void updateSelectionSummary() {
        int selectedCount = 0;
        for (JGitEngine.GitFileStatus s : changedFiles) {
            if (s.selected) selectedCount++;
        }
        tvFilesHeader.setText("Modified Files (" + selectedCount + " of " + changedFiles.size() + " selected - Tap file to inspect diff):");
    }

    private void selectAllFiles(boolean select) {
        for (JGitEngine.GitFileStatus s : changedFiles) {
            s.selected = select;
        }
        fileAdapter.notifyDataSetChanged();
        updateSelectionSummary();
    }

    private void initGit() {
        InitGitRepoDialog.show(GitControlActivity.this, scId, projectName, new InitGitRepoDialog.InitCallback() {
            @Override
            public void onSuccess(String remoteUrl) {
                saveRemoteUrl(remoteUrl);
                Toast.makeText(GitControlActivity.this, "Git repository initialized!", Toast.LENGTH_SHORT).show();
                triggerPreCommitSyncAndLoadStatus();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(GitControlActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void doCommit() {
        String msg = etCommitMessage.getText().toString().trim();

        List<String> selectedPaths = new ArrayList<>();
        for (JGitEngine.GitFileStatus s : changedFiles) {
            if (s.selected) {
                selectedPaths.add(s.path);
            }
        }

        if (selectedPaths.isEmpty()) {
            Toast.makeText(GitControlActivity.this, "Please select at least one file to commit.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (TextUtils.isEmpty(msg)) {
            Toast.makeText(GitControlActivity.this, "Please enter a commit message", Toast.LENGTH_SHORT).show();
            return;
        }

        String username = GitHubApiClient.getStoredUsername(GitControlActivity.this);
        String email = GitHubApiClient.getStoredEmail(GitControlActivity.this);
        String remoteUrl = getSavedRemoteUrl();
        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);
        setLoading(true, "Creating Git commit & pushing to remote...");

        executor.execute(() -> {
            try {
                String commitHash = JGitEngine.commitSelectedFiles(repoDir, selectedPaths, msg, username, email);
                String shortHash = commitHash != null && commitHash.length() >= 7 ? commitHash.substring(0, 7) : commitHash;

                boolean pushed = false;
                String pushError = null;
                if (!TextUtils.isEmpty(remoteUrl)) {
                    try {
                        JGitEngine.push(repoDir, remoteUrl, token, "main");
                        pushed = true;
                    } catch (Exception pushEx) {
                        pushError = pushEx.getMessage();
                    }
                }

                boolean finalPushed = pushed;
                String finalPushError = pushError;
                mainHandler.post(() -> {
                    setLoading(false, null);
                    etCommitMessage.setText("");
                    if (finalPushed) {
                        Toast.makeText(GitControlActivity.this, "Committed & pushed successfully! (" + shortHash + ")", Toast.LENGTH_LONG).show();
                    } else if (!TextUtils.isEmpty(remoteUrl)) {
                        Toast.makeText(GitControlActivity.this, "Committed locally, but push failed: " + finalPushError, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(GitControlActivity.this, "Committed locally! (" + shortHash + ") [No remote URL configured]", Toast.LENGTH_LONG).show();
                    }
                    loadGitRepoState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    showExecutionErrorDialog("Commit Error", "Failed to create commit:\n\n" + e.getMessage());
                });
            }
        });
    }

    private void showExecutionErrorDialog(String title, String message) {
        mainHandler.post(() -> {
            new MaterialAlertDialogBuilder(GitControlActivity.this)
                    .setTitle(title)
                    .setMessage(message != null ? message : "An unknown error occurred.")
                    .setPositiveButton("OK", null)
                    .show();
        });
    }

    private void doRollbackSelected() {
        List<String> selectedPaths = new ArrayList<>();
        for (JGitEngine.GitFileStatus s : changedFiles) {
            if (s.selected) {
                selectedPaths.add(s.path);
            }
        }

        if (selectedPaths.isEmpty()) {
            Toast.makeText(GitControlActivity.this, "No files selected for rollback.", Toast.LENGTH_SHORT).show();
            return;
        }

        new MaterialAlertDialogBuilder(GitControlActivity.this)
                .setTitle("Rollback Selected Files?")
                .setMessage("This will discard all uncommitted modifications for the " + selectedPaths.size() + " selected file(s) and restore them from the last commit. Are you sure?")
                .setPositiveButton("Rollback Selected", (d, w) -> {
                    LinearLayout layout = new LinearLayout(GitControlActivity.this);
                    layout.setOrientation(LinearLayout.VERTICAL);
                    layout.setPadding(48, 36, 48, 36);

                    TextView tvStatus = new TextView(GitControlActivity.this);
                    tvStatus.setText("Stage 1/3: Checking out clean files from Git commit history...");
                    tvStatus.setTextSize(14);
                    tvStatus.setPadding(0, 0, 0, 24);
                    layout.addView(tvStatus);

                    ProgressBar pb = new ProgressBar(GitControlActivity.this, null, android.R.attr.progressBarStyleHorizontal);
                    pb.setIndeterminate(true);
                    layout.addView(pb);

                    androidx.appcompat.app.AlertDialog progressDialog = new MaterialAlertDialogBuilder(GitControlActivity.this)
                            .setTitle("Rolling Back Commit Changes")
                            .setView(layout)
                            .setCancelable(false)
                            .create();

                    progressDialog.show();

                    executor.execute(() -> {
                        try {
                            // Stage 1: JGit rollback
                            JGitEngine.rollbackFiles(repoDir, selectedPaths);

                            // Stage 2: Re-encrypt and sync back to Sketchware project data
                            mainHandler.post(() -> tvStatus.setText("Stage 2/3: Re-encrypting metadata & restoring project files..."));
                            SketchwareGitSync.syncGitWorkingDirToProject(GitControlActivity.this, scId);

                            // Stage 3: Reload canvas and UI state
                            mainHandler.post(() -> tvStatus.setText("Stage 3/3: Refreshing project data & canvas..."));
                            Thread.sleep(300);

                            mainHandler.post(() -> {
                                if (progressDialog.isShowing()) progressDialog.dismiss();
                                Toast.makeText(GitControlActivity.this, "Selected files rolled back successfully!", Toast.LENGTH_SHORT).show();
                                loadGitRepoState();
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                if (progressDialog.isShowing()) progressDialog.dismiss();
                                showExecutionErrorDialog("Rollback Failed", "Failed to rollback selected files:\n\n" + (e.getMessage() != null ? e.getMessage() : e.toString()));
                            });
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void doResetHard() {
        new MaterialAlertDialogBuilder(GitControlActivity.this)
                .setTitle("Discard All Uncommitted Changes?")
                .setMessage("This will reset all modified project files back to the last commit. All uncommitted work will be permanently discarded.")
                .setPositiveButton("Discard Changes", (d, w) -> {
                    LinearLayout layout = new LinearLayout(GitControlActivity.this);
                    layout.setOrientation(LinearLayout.VERTICAL);
                    layout.setPadding(48, 36, 48, 36);

                    TextView tvStatus = new TextView(GitControlActivity.this);
                    tvStatus.setText("Stage 1/3: Resetting Git working tree to HEAD...");
                    tvStatus.setTextSize(14);
                    tvStatus.setPadding(0, 0, 0, 24);
                    layout.addView(tvStatus);

                    ProgressBar pb = new ProgressBar(GitControlActivity.this, null, android.R.attr.progressBarStyleHorizontal);
                    pb.setIndeterminate(true);
                    layout.addView(pb);

                    androidx.appcompat.app.AlertDialog progressDialog = new MaterialAlertDialogBuilder(GitControlActivity.this)
                            .setTitle("Resetting Working Directory")
                            .setView(layout)
                            .setCancelable(false)
                            .create();

                    progressDialog.show();

                    executor.execute(() -> {
                        try {
                            // Stage 1: Reset Git repository
                            JGitEngine.resetHard(repoDir);

                            // Stage 2: Re-encrypt and sync back to Sketchware project data
                            mainHandler.post(() -> tvStatus.setText("Stage 2/3: Re-encrypting metadata & restoring project files..."));
                            SketchwareGitSync.syncGitWorkingDirToProject(GitControlActivity.this, scId);

                            // Stage 3: Reload canvas and UI state
                            mainHandler.post(() -> tvStatus.setText("Stage 3/3: Refreshing project data & canvas..."));
                            Thread.sleep(300);

                            mainHandler.post(() -> {
                                if (progressDialog.isShowing()) progressDialog.dismiss();
                                Toast.makeText(GitControlActivity.this, "Working directory reset successfully!", Toast.LENGTH_SHORT).show();
                                loadGitRepoState();
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                if (progressDialog.isShowing()) progressDialog.dismiss();
                                showExecutionErrorDialog("Reset Failed", "Failed to reset working directory:\n\n" + (e.getMessage() != null ? e.getMessage() : e.toString()));
                            });
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setLoading(boolean loading, String message) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (loading && message != null) {
            tvRepoStatus.setText(message);
        }
        btnCommit.setEnabled(!loading);
        btnSelectAll.setEnabled(!loading);
        btnDeselectAll.setEnabled(!loading);
        btnRollbackSelected.setEnabled(!loading);
        btnReset.setEnabled(!loading);
        if (btnRefresh != null) btnRefresh.setEnabled(!loading);
        if (btnOpenTools != null) btnOpenTools.setEnabled(!loading);
        btnInitGit.setEnabled(!loading);
    }

    private class GitFileAdapter extends ArrayAdapter<JGitEngine.GitFileStatus> {
        GitFileAdapter(Context context, List<JGitEngine.GitFileStatus> objects) {
            super(context, 0, objects);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            LinearLayout row;
            MaterialCheckBox checkBox;
            TextView tvStatusBadge;
            TextView tvPath;

            if (convertView == null) {
                row = new LinearLayout(getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(16, 12, 16, 12);
                row.setGravity(Gravity.CENTER_VERTICAL);

                checkBox = new MaterialCheckBox(getContext());
                checkBox.setFocusable(false);
                checkBox.setFocusableInTouchMode(false);
                row.addView(checkBox);

                tvStatusBadge = new TextView(getContext());
                tvStatusBadge.setTextSize(11);
                tvStatusBadge.setTypeface(null, Typeface.BOLD);
                tvStatusBadge.setPadding(8, 0, 12, 0);
                row.addView(tvStatusBadge);

                tvPath = new TextView(getContext());
                tvPath.setTextSize(13);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvPath.setLayoutParams(p);
                row.addView(tvPath);
            } else {
                row = (LinearLayout) convertView;
                checkBox = (MaterialCheckBox) row.getChildAt(0);
                tvStatusBadge = (TextView) row.getChildAt(1);
                tvPath = (TextView) row.getChildAt(2);
            }

            JGitEngine.GitFileStatus item = getItem(position);
            if (item != null) {
                checkBox.setOnCheckedChangeListener(null);
                checkBox.setChecked(item.selected);
                checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    item.selected = isChecked;
                    updateSelectionSummary();
                });

                tvPath.setText(item.path);

                switch (item.statusType) {
                    case "ADDED":
                        tvStatusBadge.setText("[ADDED]");
                        tvStatusBadge.setTextColor(0xFF2E7D32); // Green
                        break;
                    case "DELETED":
                        tvStatusBadge.setText("[DELETED]");
                        tvStatusBadge.setTextColor(0xFFC62828); // Red
                        break;
                    case "UNTRACKED":
                        tvStatusBadge.setText("[UNTRACKED]");
                        tvStatusBadge.setTextColor(0xFF757575); // Grey
                        break;
                    case "MODIFIED":
                    default:
                        tvStatusBadge.setText("[MODIFIED]");
                        tvStatusBadge.setTextColor(0xFF1565C0); // Blue
                        break;
                }
            }

            return row;
        }
    }
}
