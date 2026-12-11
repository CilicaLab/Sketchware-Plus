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
    private TextView tvFilesHeader;
    private ListView lvChangedFiles;
    private EditText etCommitMessage;

    private MaterialButton btnCommitPush;
    private MaterialButton btnUpdateProject;
    private MaterialButton btnPull;
    private MaterialButton btnFetch;
    private MaterialButton btnPullRequests;

    private MaterialButton btnSelectAll;
    private MaterialButton btnDeselectAll;
    private MaterialButton btnRollbackSelected;
    private MaterialButton btnReset;
    private MaterialButton btnRefresh;

    private MaterialButton btnBranches;
    private MaterialButton btnLog;
    private MaterialButton btnInitGit;
    private MaterialButton btnAccount;

    private MaterialCardView cardUnpushedBanner;
    private TextView tvUnpushedText;
    private MaterialButton btnPushUnpushed;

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
        toolbar.setTitle("Git Version Control - " + (projectName != null ? projectName : scId));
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

        // 1. Overview Card
        MaterialCardView cardOverview = new MaterialCardView(this);
        cardOverview.setCardElevation(0);
        cardOverview.setStrokeWidth(2);
        cardOverview.setUseCompatPadding(true);

        LinearLayout innerOverview = new LinearLayout(this);
        innerOverview.setOrientation(LinearLayout.VERTICAL);
        innerOverview.setPadding(32, 24, 32, 24);

        tvRepoStatus = new TextView(this);
        tvRepoStatus.setTextSize(14);
        innerOverview.addView(tvRepoStatus);

        tvCurrentBranch = new TextView(this);
        tvCurrentBranch.setTextSize(14);
        tvCurrentBranch.setPadding(0, 8, 0, 0);
        innerOverview.addView(tvCurrentBranch);

        cardOverview.addView(innerOverview);
        content.addView(cardOverview);

        // Unpushed Commit Banner Card
        cardUnpushedBanner = new MaterialCardView(this);
        cardUnpushedBanner.setCardElevation(0);
        cardUnpushedBanner.setStrokeWidth(2);
        cardUnpushedBanner.setUseCompatPadding(true);
        cardUnpushedBanner.setVisibility(View.GONE);

        LinearLayout innerUnpushed = new LinearLayout(this);
        innerUnpushed.setOrientation(LinearLayout.VERTICAL);
        innerUnpushed.setPadding(32, 24, 32, 24);

        tvUnpushedText = new TextView(this);
        tvUnpushedText.setText(" You have local commits that have not been pushed to remote.");
        tvUnpushedText.setTextSize(14);
        tvUnpushedText.setTypeface(null, Typeface.BOLD);
        innerUnpushed.addView(tvUnpushedText);

        btnPushUnpushed = new MaterialButton(this);
        btnPushUnpushed.setText("Push Pending Commits Now");
        LinearLayout.LayoutParams pushBtnParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pushBtnParams.setMargins(0, 16, 0, 0);
        btnPushUnpushed.setLayoutParams(pushBtnParams);
        innerUnpushed.addView(btnPushUnpushed);

        cardUnpushedBanner.addView(innerUnpushed);
        content.addView(cardUnpushedBanner);

        btnInitGit = new MaterialButton(this);
        btnInitGit.setText("Enable / Initialize Git");
        btnInitGit.setIconResource(R.drawable.ic_github);
        content.addView(btnInitGit);

        layoutWorkspace = new LinearLayout(this);
        layoutWorkspace.setOrientation(LinearLayout.VERTICAL);

        // 2. Collaboration Card
        MaterialCardView cardCollab = new MaterialCardView(this);
        cardCollab.setCardElevation(0);
        cardCollab.setStrokeWidth(2);
        cardCollab.setUseCompatPadding(true);

        LinearLayout innerCollab = new LinearLayout(this);
        innerCollab.setOrientation(LinearLayout.VERTICAL);
        innerCollab.setPadding(32, 24, 32, 24);

        TextView tvCollabHeader = new TextView(this);
        tvCollabHeader.setText("Remote Collaboration:");
        tvCollabHeader.setPadding(0, 0, 0, 12);
        innerCollab.addView(tvCollabHeader);

        LinearLayout rowCollab1 = new LinearLayout(this);
        rowCollab1.setOrientation(LinearLayout.HORIZONTAL);

        btnCommitPush = new MaterialButton(this);
        btnCommitPush.setText("Commit & Push");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p1.setMarginEnd(8);
        btnCommitPush.setLayoutParams(p1);
        rowCollab1.addView(btnCommitPush);

        btnUpdateProject = new MaterialButton(this);
        btnUpdateProject.setText("Update Project");
        LinearLayout.LayoutParams pUp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnUpdateProject.setLayoutParams(pUp);
        rowCollab1.addView(btnUpdateProject);

        innerCollab.addView(rowCollab1);

        LinearLayout rowCollab2 = new LinearLayout(this);
        rowCollab2.setOrientation(LinearLayout.HORIZONTAL);
        rowCollab2.setPadding(0, 12, 0, 0);

        btnPull = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPull.setText("Pull");
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p2.setMarginEnd(8);
        btnPull.setLayoutParams(p2);
        rowCollab2.addView(btnPull);

        btnFetch = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnFetch.setText("Fetch");
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p3.setMarginEnd(8);
        btnFetch.setLayoutParams(p3);
        rowCollab2.addView(btnFetch);

        btnPullRequests = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPullRequests.setText("Pull Requests");
        LinearLayout.LayoutParams pPr = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnPullRequests.setLayoutParams(pPr);
        rowCollab2.addView(btnPullRequests);

        innerCollab.addView(rowCollab2);
        cardCollab.addView(innerCollab);
        layoutWorkspace.addView(cardCollab);

        // 3. Commit Message Card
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
        etCommitMessage = new EditText(this);
        tilCommit.addView(etCommitMessage);
        innerCommit.addView(tilCommit);

        cardCommit.addView(innerCommit);
        layoutWorkspace.addView(cardCommit);

        // 4. Working Tree Changes Card with Checkboxes & Rollback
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
        pr2.setMarginEnd(8);
        btnReset.setLayoutParams(pr2);
        rowRollback.addView(btnReset);

        btnRefresh = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnRefresh.setText("Refresh");
        btnRefresh.setIconResource(R.drawable.ic_mtrl_refresh);
        LinearLayout.LayoutParams pr3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRefresh.setLayoutParams(pr3);
        rowRollback.addView(btnRefresh);

        innerChanges.addView(rowRollback);
        cardChanges.addView(innerChanges);
        layoutWorkspace.addView(cardChanges);

        // 5. History & Branches Card
        MaterialCardView cardTools = new MaterialCardView(this);
        cardTools.setCardElevation(0);
        cardTools.setStrokeWidth(2);
        cardTools.setUseCompatPadding(true);

        LinearLayout innerTools = new LinearLayout(this);
        innerTools.setOrientation(LinearLayout.HORIZONTAL);
        innerTools.setPadding(32, 24, 32, 24);

        btnBranches = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnBranches.setText("Branch Manager");
        LinearLayout.LayoutParams pb1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pb1.setMarginEnd(8);
        btnBranches.setLayoutParams(pb1);
        innerTools.addView(btnBranches);

        btnLog = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnLog.setText("Commit History");
        LinearLayout.LayoutParams pb2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnLog.setLayoutParams(pb2);
        innerTools.addView(btnLog);

        cardTools.addView(innerTools);
        layoutWorkspace.addView(cardTools);

        content.addView(layoutWorkspace);

        btnAccount = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnAccount.setText("GitHub Account Settings");
        btnAccount.setIconResource(R.drawable.ic_github);
        content.addView(btnAccount);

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
        btnCommitPush.setOnClickListener(v -> doCommitAndPush());
        btnUpdateProject.setOnClickListener(v -> doUpdateProject());
        btnPull.setOnClickListener(v -> doPull());
        btnFetch.setOnClickListener(v -> doFetch());
        btnPullRequests.setOnClickListener(v -> GitPullRequestDialog.show(GitControlActivity.this, scId, getSavedRemoteUrl()));
        btnSelectAll.setOnClickListener(v -> selectAllFiles(true));
        btnDeselectAll.setOnClickListener(v -> selectAllFiles(false));
        btnRollbackSelected.setOnClickListener(v -> doRollbackSelected());
        btnReset.setOnClickListener(v -> doResetHard());
        btnRefresh.setOnClickListener(v -> {
            Toast.makeText(GitControlActivity.this, "Refreshing Git workspace...", Toast.LENGTH_SHORT).show();
            triggerPreCommitSyncAndLoadStatus();
        });
        btnBranches.setOnClickListener(v -> GitBranchDialog.show(GitControlActivity.this, scId, branch -> loadGitRepoState()));
        btnLog.setOnClickListener(v -> GitLogDialog.show(GitControlActivity.this, scId));
        btnPushUnpushed.setOnClickListener(v -> pushUnpushedCommits());
        btnAccount.setOnClickListener(v -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)));

        triggerPreCommitSyncAndLoadStatus();
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        android.view.MenuItem refreshItem = menu.add(android.view.Menu.NONE, 1001, android.view.Menu.NONE, "Refresh");
        refreshItem.setIcon(R.drawable.ic_mtrl_refresh);
        refreshItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == 1001) {
            Toast.makeText(this, "Refreshing Git workspace...", Toast.LENGTH_SHORT).show();
            triggerPreCommitSyncAndLoadStatus();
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

    private JGitEngine.SimpleProgressMonitor createProgressMonitor(String defaultPrefix) {
        return new JGitEngine.SimpleProgressMonitor((taskName, completed, totalWork) -> {
            mainHandler.post(() -> {
                String prefix = !TextUtils.isEmpty(taskName) ? taskName : defaultPrefix;
                if (totalWork > 0) {
                    progressBar.setIndeterminate(false);
                    progressBar.setMax(totalWork);
                    progressBar.setProgress(completed);
                    int pct = (int) (((float) completed / totalWork) * 100);
                    tvRepoStatus.setText(prefix + ": " + pct + "% (" + completed + "/" + totalWork + ")");
                } else {
                    progressBar.setIndeterminate(true);
                    tvRepoStatus.setText(prefix + "... (" + completed + " objects)");
                }
            });
        });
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
            btnInitGit.setVisibility(View.VISIBLE);
            layoutWorkspace.setVisibility(View.GONE);
            cardUnpushedBanner.setVisibility(View.GONE);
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
                List<JGitEngine.CommitInfo> unpushed = JGitEngine.getUnpushedCommits(repoDir, currentBranch);

                mainHandler.post(() -> {
                    changedFiles.clear();
                    if (statusList != null) {
                        changedFiles.addAll(statusList);
                    }

                    fileAdapter.notifyDataSetChanged();
                    updateSelectionSummary();

                    tvRepoStatus.setText("Remote: " + (remoteUrl.isEmpty() ? "Not connected" : remoteUrl));
                    tvCurrentBranch.setText( currentBranch + " (" + (statusList != null ? statusList.size() : 0) + " modified files)");

                    if (unpushed != null && !unpushed.isEmpty()) {
                        cardUnpushedBanner.setVisibility(View.VISIBLE);
                        JGitEngine.CommitInfo latestUnpushed = unpushed.get(0);
                        tvUnpushedText.setText(unpushed.size() + " unpushed commit(s) pending (" + latestUnpushed.shortMessage + "). Tap to Push now.");
                    } else {
                        cardUnpushedBanner.setVisibility(View.GONE);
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

    private void doCommitAndPush() {
        if (!GitHubApiClient.isLoggedIn(GitControlActivity.this)) {
            new MaterialAlertDialogBuilder(GitControlActivity.this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to push your commits.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(GitControlActivity.this, "No remote URL set. Please tap 'Enable / Initialize Git' to set a GitHub remote.", Toast.LENGTH_LONG).show();
            return;
        }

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

        String message = etCommitMessage.getText().toString().trim();
        if (TextUtils.isEmpty(message)) {
            Toast.makeText(GitControlActivity.this, "Please enter a commit message", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);
        String username = GitHubApiClient.getStoredUsername(GitControlActivity.this);
        String email = GitHubApiClient.getStoredEmail(GitControlActivity.this);

        setLoading(true, "Committing selected files & pushing changes...");
        executor.execute(() -> {
            try {
                String commitHash = JGitEngine.commitSelectedFiles(repoDir, selectedPaths, message, username, email);
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Uploading objects");

                try {
                    JGitEngine.push(repoDir, remoteUrl, token, "main", monitor);
                    mainHandler.post(() -> {
                        setLoading(false, null);
                        etCommitMessage.setText("");
                        Toast.makeText(GitControlActivity.this, "Successfully Committed & Pushed! (" + (commitHash != null && commitHash.length() >= 7 ? commitHash.substring(0, 7) : commitHash) + ")", Toast.LENGTH_LONG).show();
                        loadGitRepoState();
                    });
                } catch (Exception pushEx) {
                    mainHandler.post(() -> {
                        setLoading(false, null);
                        new MaterialAlertDialogBuilder(GitControlActivity.this)
                                .setTitle("Push Failed")
                                .setMessage("Committed locally (" + (commitHash != null && commitHash.length() >= 7 ? commitHash.substring(0, 7) : commitHash) + "), but pushing to GitHub failed:\n" + pushEx.getMessage() + "\n\nYou can push your pending commit anytime using the unpushed commit notification.")
                                .setPositiveButton("Check Account", (d, w) -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)))
                                .setNegativeButton("OK", null)
                                .show();
                        loadGitRepoState();
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Commit error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void pushUnpushedCommits() {
        if (!GitHubApiClient.isLoggedIn(GitControlActivity.this)) {
            new MaterialAlertDialogBuilder(GitControlActivity.this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to push your commits.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(GitControlActivity.this, "No remote URL set.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);
        setLoading(true, "Pushing unpushed commits to remote...");

        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Pushing commits");
                JGitEngine.push(repoDir, remoteUrl, token, "main", monitor);
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Unpushed commits successfully pushed!", Toast.LENGTH_LONG).show();
                    loadGitRepoState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Push error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void doUpdateProject() {
        if (!GitHubApiClient.isLoggedIn(GitControlActivity.this)) {
            new MaterialAlertDialogBuilder(GitControlActivity.this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to update project from remote repository.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(GitControlActivity.this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);

        setLoading(true, "Updating project from GitHub remote...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Downloading project updates");
                JGitEngine.fetch(repoDir, remoteUrl, token, monitor);
                JGitEngine.pull(repoDir, remoteUrl, token, "main", monitor);
                SketchwareGitSync.syncGitWorkingDirToProject(GitControlActivity.this, scId);

                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Project updated successfully from remote!", Toast.LENGTH_LONG).show();
                    loadGitRepoState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Update Project error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void doPull() {
        if (!GitHubApiClient.isLoggedIn(GitControlActivity.this)) {
            new MaterialAlertDialogBuilder(GitControlActivity.this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to pull from the remote repository.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitControlActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(GitControlActivity.this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);

        setLoading(true, "Pulling latest changes from GitHub...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Pulling changes");
                JGitEngine.pull(repoDir, remoteUrl, token, "main", monitor);
                SketchwareGitSync.syncGitWorkingDirToProject(GitControlActivity.this, scId);

                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Successfully pulled and updated project!", Toast.LENGTH_LONG).show();
                    loadGitRepoState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Pull error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void doFetch() {
        String remoteUrl = getSavedRemoteUrl();
        String token = GitHubApiClient.getStoredToken(GitControlActivity.this);

        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(GitControlActivity.this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true, "Fetching remote objects...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Fetching objects");
                JGitEngine.fetch(repoDir, remoteUrl, token, monitor);
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Fetch completed successfully!", Toast.LENGTH_SHORT).show();
                    loadGitRepoState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitControlActivity.this, "Fetch error: " + e.getMessage(), Toast.LENGTH_LONG).show();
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
        btnCommitPush.setEnabled(!loading);
        btnUpdateProject.setEnabled(!loading);
        btnPull.setEnabled(!loading);
        btnFetch.setEnabled(!loading);
        btnPullRequests.setEnabled(!loading);
        btnSelectAll.setEnabled(!loading);
        btnDeselectAll.setEnabled(!loading);
        btnRollbackSelected.setEnabled(!loading);
        btnReset.setEnabled(!loading);
        if (btnRefresh != null) btnRefresh.setEnabled(!loading);
        btnUpdateProject.setEnabled(!loading);
        btnPull.setEnabled(!loading);
        btnFetch.setEnabled(!loading);
        btnPullRequests.setEnabled(!loading);
        btnSelectAll.setEnabled(!loading);
        btnDeselectAll.setEnabled(!loading);
        btnRollbackSelected.setEnabled(!loading);
        btnReset.setEnabled(!loading);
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
