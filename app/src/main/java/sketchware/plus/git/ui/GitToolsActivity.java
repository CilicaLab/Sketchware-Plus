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
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sketchware.plus.R;
import sketchware.plus.git.GitHubApiClient;
import sketchware.plus.git.JGitEngine;
import sketchware.plus.git.SketchwareGitSync;

/**
 * Secondary Material 3 activity for Git remote sync, branches, history logs, and account management.
 */
public class GitToolsActivity extends AppCompatActivity {

    public static final String EXTRA_SC_ID = "sc_id";
    public static final String EXTRA_PROJECT_NAME = "project_name";
    private static final String PREF_REMOTE_URL_PREFIX = "git_remote_url_";

    private String scId;
    private String projectName;
    private File repoDir;
    private ExecutorService executor;
    private Handler mainHandler;

    private TextView tvRemoteUrlStatus;
    private TextView tvAccountStatus;
    private TextView tvUnpushedText;

    private MaterialButton btnUpdateProject;
    private MaterialButton btnPull;
    private MaterialButton btnFetch;
    private MaterialButton btnPushUnpushed;
    private MaterialButton btnPullRequests;

    private MaterialButton btnBranches;
    private MaterialButton btnLog;
    private MaterialButton btnEditRemoteUrl;
    private MaterialButton btnAccount;

    private MaterialCardView cardUnpushedBanner;
    private ProgressBar progressBar;

    public static void start(Context context, String scId, String projectName) {
        if (context == null || TextUtils.isEmpty(scId)) return;
        Intent intent = new Intent(context, GitToolsActivity.class);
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
        toolbar.setTitle("Git Tools & Remote - " + (projectName != null ? projectName : scId));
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

        // 1. Unpushed Commit Banner Card
        cardUnpushedBanner = new MaterialCardView(this);
        cardUnpushedBanner.setCardElevation(0);
        cardUnpushedBanner.setStrokeWidth(2);
        cardUnpushedBanner.setUseCompatPadding(true);
        cardUnpushedBanner.setVisibility(View.GONE);

        LinearLayout innerUnpushed = new LinearLayout(this);
        innerUnpushed.setOrientation(LinearLayout.VERTICAL);
        innerUnpushed.setPadding(32, 24, 32, 24);

        tvUnpushedText = new TextView(this);
        tvUnpushedText.setText("You have local commits that have not been pushed to remote.");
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

        // 2. Remote Sync Card (Material 3)
        MaterialCardView cardSync = new MaterialCardView(this);
        cardSync.setCardElevation(0);
        cardSync.setStrokeWidth(2);
        cardSync.setUseCompatPadding(true);

        LinearLayout innerSync = new LinearLayout(this);
        innerSync.setOrientation(LinearLayout.VERTICAL);
        innerSync.setPadding(32, 24, 32, 24);

        TextView tvSyncHeader = new TextView(this);
        tvSyncHeader.setText("Remote Synchronization:");
        tvSyncHeader.setTextSize(14);
        tvSyncHeader.setTypeface(null, Typeface.BOLD);
        tvSyncHeader.setPadding(0, 0, 0, 12);
        innerSync.addView(tvSyncHeader);

        tvRemoteUrlStatus = new TextView(this);
        tvRemoteUrlStatus.setTextSize(13);
        tvRemoteUrlStatus.setPadding(0, 0, 0, 16);
        innerSync.addView(tvRemoteUrlStatus);

        btnUpdateProject = new MaterialButton(this);
        btnUpdateProject.setText("Update Project from Remote");
        LinearLayout.LayoutParams pFull = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnUpdateProject.setLayoutParams(pFull);
        innerSync.addView(btnUpdateProject);

        LinearLayout rowSyncBtns = new LinearLayout(this);
        rowSyncBtns.setOrientation(LinearLayout.HORIZONTAL);
        rowSyncBtns.setPadding(0, 12, 0, 0);

        btnPull = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPull.setText("Pull");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p1.setMarginEnd(8);
        btnPull.setLayoutParams(p1);
        rowSyncBtns.addView(btnPull);

        btnFetch = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnFetch.setText("Fetch");
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnFetch.setLayoutParams(p2);
        rowSyncBtns.addView(btnFetch);

        innerSync.addView(rowSyncBtns);

        btnPullRequests = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPullRequests.setText("View Pull Requests");
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p3.setMargins(0, 12, 0, 0);
        btnPullRequests.setLayoutParams(p3);
        innerSync.addView(btnPullRequests);
        cardSync.addView(innerSync);
        content.addView(cardSync);

        // 3. Branches & Commit History Card (Material 3)
        MaterialCardView cardBranchesHistory = new MaterialCardView(this);
        cardBranchesHistory.setCardElevation(0);
        cardBranchesHistory.setStrokeWidth(2);
        cardBranchesHistory.setUseCompatPadding(true);

        LinearLayout innerBH = new LinearLayout(this);
        innerBH.setOrientation(LinearLayout.VERTICAL);
        innerBH.setPadding(32, 24, 32, 24);

        TextView tvBHHeader = new TextView(this);
        tvBHHeader.setText("Branches & History:");
        tvBHHeader.setTextSize(14);
        tvBHHeader.setTypeface(null, Typeface.BOLD);
        tvBHHeader.setPadding(0, 0, 0, 12);
        innerBH.addView(tvBHHeader);

        LinearLayout rowBHBtns = new LinearLayout(this);
        rowBHBtns.setOrientation(LinearLayout.HORIZONTAL);

        btnBranches = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnBranches.setText("Branch Manager");
        LinearLayout.LayoutParams pb1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pb1.setMarginEnd(8);
        btnBranches.setLayoutParams(pb1);
        rowBHBtns.addView(btnBranches);

        btnLog = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnLog.setText("Commit History");
        LinearLayout.LayoutParams pb2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnLog.setLayoutParams(pb2);
        rowBHBtns.addView(btnLog);

        innerBH.addView(rowBHBtns);
        cardBranchesHistory.addView(innerBH);
        content.addView(cardBranchesHistory);

        // 4. Remote Repository Config & Account Card
        MaterialCardView cardConfig = new MaterialCardView(this);
        cardConfig.setCardElevation(0);
        cardConfig.setStrokeWidth(2);
        cardConfig.setUseCompatPadding(true);

        LinearLayout innerConfig = new LinearLayout(this);
        innerConfig.setOrientation(LinearLayout.VERTICAL);
        innerConfig.setPadding(32, 24, 32, 24);

        TextView tvConfigHeader = new TextView(this);
        tvConfigHeader.setText("Repository & Account Settings:");
        tvConfigHeader.setTextSize(14);
        tvConfigHeader.setTypeface(null, Typeface.BOLD);
        tvConfigHeader.setPadding(0, 0, 0, 12);
        innerConfig.addView(tvConfigHeader);

        tvAccountStatus = new TextView(this);
        tvAccountStatus.setTextSize(13);
        tvAccountStatus.setPadding(0, 0, 0, 16);
        innerConfig.addView(tvAccountStatus);

        btnEditRemoteUrl = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnEditRemoteUrl.setText("Configure Remote URL");
        LinearLayout.LayoutParams pConfig1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnEditRemoteUrl.setLayoutParams(pConfig1);
        innerConfig.addView(btnEditRemoteUrl);

        btnAccount = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnAccount.setText("GitHub Account Settings");
        btnAccount.setIconResource(R.drawable.ic_github);
        LinearLayout.LayoutParams pConfig2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pConfig2.setMargins(0, 12, 0, 0);
        btnAccount.setLayoutParams(pConfig2);
        innerConfig.addView(btnAccount);

        cardConfig.addView(innerConfig);
        content.addView(cardConfig);

        scrollView.addView(content);
        root.addView(scrollView);

        setContentView(root);

        btnUpdateProject.setOnClickListener(v -> doUpdateProject());
        btnPull.setOnClickListener(v -> doPull());
        btnFetch.setOnClickListener(v -> doFetch());
        btnPullRequests.setOnClickListener(v -> GitPullRequestDialog.show(GitToolsActivity.this, scId, getSavedRemoteUrl()));
        btnBranches.setOnClickListener(v -> GitBranchDialog.show(GitToolsActivity.this, scId, branch -> loadState()));
        btnLog.setOnClickListener(v -> GitLogDialog.show(GitToolsActivity.this, scId));
        btnPushUnpushed.setOnClickListener(v -> pushUnpushedCommits());
        btnEditRemoteUrl.setOnClickListener(v -> editRemoteUrl());
        btnAccount.setOnClickListener(v -> startActivity(new Intent(GitToolsActivity.this, GitHubAuthActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadState();
    }

    private void loadState() {
        String remoteUrl = getSavedRemoteUrl();
        tvRemoteUrlStatus.setText("Remote URL: " + (TextUtils.isEmpty(remoteUrl) ? "Not configured" : remoteUrl));

        boolean loggedIn = GitHubApiClient.isLoggedIn(this);
        String username = GitHubApiClient.getStoredUsername(this);
        tvAccountStatus.setText("GitHub Account: " + (loggedIn ? ("Logged in as @" + username) : "Not logged in"));

        executor.execute(() -> {
            try {
                List<String> branches = JGitEngine.getBranches(repoDir);
                String currentBranch = branches.isEmpty() ? "main" : JGitEngine.getCurrentBranch(repoDir);
                List<JGitEngine.CommitInfo> unpushed = JGitEngine.getUnpushedCommits(repoDir, currentBranch);

                mainHandler.post(() -> {
                    if (unpushed != null && !unpushed.isEmpty()) {
                        cardUnpushedBanner.setVisibility(View.VISIBLE);
                        JGitEngine.CommitInfo latestUnpushed = unpushed.get(0);
                        tvUnpushedText.setText(unpushed.size() + " unpushed commit(s) pending (" + latestUnpushed.shortMessage + "). Tap to Push now.");
                    } else {
                        cardUnpushedBanner.setVisibility(View.GONE);
                    }
                });
            } catch (Exception ignored) {}
        });
    }

    private void editRemoteUrl() {
        TextInputLayout til = new TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle);
        til.setHint("Remote Repository URL (e.g. https://github.com/user/repo.git)");
        til.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        EditText et = new EditText(this);
        et.setText(getSavedRemoteUrl());
        til.addView(et);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Configure Remote Repository")
                .setView(til)
                .setPositiveButton("Save", (d, w) -> {
                    String url = et.getText().toString().trim();
                    saveRemoteUrl(url);
                    Toast.makeText(GitToolsActivity.this, "Remote URL saved!", Toast.LENGTH_SHORT).show();
                    loadState();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pushUnpushedCommits() {
        if (!GitHubApiClient.isLoggedIn(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to push your commits.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitToolsActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(this, "No remote URL set.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(this);
        setLoading(true, "Pushing unpushed commits to remote...");

        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Pushing commits");
                JGitEngine.push(repoDir, remoteUrl, token, "main", monitor);
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitToolsActivity.this, "Unpushed commits successfully pushed!", Toast.LENGTH_LONG).show();
                    loadState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    showErrorDialog("Push Failed", "Error pushing commits:\n\n" + e.getMessage());
                });
            }
        });
    }

    private void doUpdateProject() {
        if (!GitHubApiClient.isLoggedIn(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to update project from remote repository.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitToolsActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(this);

        setLoading(true, "Updating project from GitHub remote...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Downloading project updates");
                JGitEngine.fetch(repoDir, remoteUrl, token, monitor);
                JGitEngine.pull(repoDir, remoteUrl, token, "main", monitor);
                SketchwareGitSync.syncGitWorkingDirToProject(GitToolsActivity.this, scId);

                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitToolsActivity.this, "Project updated successfully from remote!", Toast.LENGTH_LONG).show();
                    loadState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    showErrorDialog("Update Project Failed", "Error updating project:\n\n" + e.getMessage());
                });
            }
        });
    }

    private void doPull() {
        if (!GitHubApiClient.isLoggedIn(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("GitHub Sign-In Required")
                    .setMessage("You must be logged in to GitHub to pull from the remote repository.")
                    .setPositiveButton("Sign In Now", (d, w) -> startActivity(new Intent(GitToolsActivity.this, GitHubAuthActivity.class)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        String remoteUrl = getSavedRemoteUrl();
        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_SHORT).show();
            return;
        }

        String token = GitHubApiClient.getStoredToken(this);

        setLoading(true, "Pulling latest changes from GitHub...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Pulling changes");
                JGitEngine.pull(repoDir, remoteUrl, token, "main", monitor);
                SketchwareGitSync.syncGitWorkingDirToProject(GitToolsActivity.this, scId);

                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitToolsActivity.this, "Successfully pulled and updated project!", Toast.LENGTH_LONG).show();
                    loadState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    showErrorDialog("Pull Failed", "Error pulling from remote:\n\n" + e.getMessage());
                });
            }
        });
    }

    private void doFetch() {
        String remoteUrl = getSavedRemoteUrl();
        String token = GitHubApiClient.getStoredToken(this);

        if (TextUtils.isEmpty(remoteUrl)) {
            Toast.makeText(this, "Remote URL missing. Please configure remote repository.", Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true, "Fetching remote objects...");
        executor.execute(() -> {
            try {
                JGitEngine.SimpleProgressMonitor monitor = createProgressMonitor("Fetching objects");
                JGitEngine.fetch(repoDir, remoteUrl, token, monitor);
                mainHandler.post(() -> {
                    setLoading(false, null);
                    Toast.makeText(GitToolsActivity.this, "Fetch completed successfully!", Toast.LENGTH_SHORT).show();
                    loadState();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false, null);
                    showErrorDialog("Fetch Failed", "Error fetching from remote:\n\n" + e.getMessage());
                });
            }
        });
    }

    private JGitEngine.SimpleProgressMonitor createProgressMonitor(String defaultPrefix) {
        return new JGitEngine.SimpleProgressMonitor((taskName, completed, totalWork) -> {
            mainHandler.post(() -> {
                if (totalWork > 0) {
                    progressBar.setIndeterminate(false);
                    progressBar.setMax(totalWork);
                    progressBar.setProgress(completed);
                } else {
                    progressBar.setIndeterminate(true);
                }
            });
        });
    }

    private void setLoading(boolean loading, String message) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnUpdateProject.setEnabled(!loading);
        btnPull.setEnabled(!loading);
        btnFetch.setEnabled(!loading);
        btnPullRequests.setEnabled(!loading);
        btnBranches.setEnabled(!loading);
        btnLog.setEnabled(!loading);
        btnEditRemoteUrl.setEnabled(!loading);
        btnAccount.setEnabled(!loading);
    }

    private void showErrorDialog(String title, String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message != null ? message : "An unknown error occurred.")
                .setPositiveButton("OK", null)
                .show();
    }

    private String getSavedRemoteUrl() {
        SharedPreferences pref = getSharedPreferences("sketchware_git_prefs", Context.MODE_PRIVATE);
        return pref.getString(PREF_REMOTE_URL_PREFIX + scId, "");
    }

    private void saveRemoteUrl(String url) {
        SharedPreferences pref = getSharedPreferences("sketchware_git_prefs", Context.MODE_PRIVATE);
        pref.edit().putString(PREF_REMOTE_URL_PREFIX + scId, url).apply();
    }
}
