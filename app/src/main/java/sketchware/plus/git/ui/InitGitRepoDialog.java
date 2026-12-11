package sketchware.plus.git.ui;

import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;

import sketchware.plus.git.GitHubApiClient;
import sketchware.plus.git.JGitEngine;
import sketchware.plus.git.SketchwareGitSync;

public class InitGitRepoDialog {

    public interface InitCallback {
        void onSuccess(String remoteUrl);
        void onError(String message);
    }

    public static void show(Context context, String scId, String defaultRepoName, InitCallback callback) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);

        RadioGroup radioGroup = new RadioGroup(context);
        RadioButton rbAuto = new RadioButton(context);
        rbAuto.setText("Automatic: Create new GitHub Repository");
        rbAuto.setChecked(true);
        RadioButton rbManual = new RadioButton(context);
        rbManual.setText("Manual: Link existing GitHub Repository URL");

        radioGroup.addView(rbAuto);
        radioGroup.addView(rbManual);
        layout.addView(radioGroup);

        TextInputLayout tilRepoName = new TextInputLayout(context, null, com.google.android.material.R.attr.textInputStyle);
        tilRepoName.setHint("Repository Name");
        tilRepoName.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        EditText etRepoName = new EditText(context);
        etRepoName.setText(defaultRepoName != null ? defaultRepoName.replaceAll("[^a-zA-Z0-9_-]", "_") : "MySketchwareApp");
        tilRepoName.addView(etRepoName);
        layout.addView(tilRepoName);

        CheckBox cbPrivate = new MaterialCheckBox(context);
        cbPrivate.setText("Private Repository");
        cbPrivate.setChecked(true);
        layout.addView(cbPrivate);

        TextInputLayout tilRemoteUrl = new TextInputLayout(context, null, com.google.android.material.R.attr.textInputStyle);
        tilRemoteUrl.setHint("Existing Remote Git URL (https://github.com/user/repo.git)");
        tilRemoteUrl.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        EditText etRemoteUrl = new EditText(context);
        tilRemoteUrl.addView(etRemoteUrl);
        tilRemoteUrl.setVisibility(LinearLayout.GONE);
        layout.addView(tilRemoteUrl);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == rbAuto.getId()) {
                tilRepoName.setVisibility(LinearLayout.VISIBLE);
                cbPrivate.setVisibility(LinearLayout.VISIBLE);
                tilRemoteUrl.setVisibility(LinearLayout.GONE);
            } else {
                tilRepoName.setVisibility(LinearLayout.GONE);
                cbPrivate.setVisibility(LinearLayout.GONE);
                tilRemoteUrl.setVisibility(LinearLayout.VISIBLE);
            }
        });

        new MaterialAlertDialogBuilder(context)
                .setTitle("Initialize Git Repository")
                .setView(layout)
                .setPositiveButton("Initialize", (dialog, which) -> {
                    if (rbAuto.isChecked()) {
                        if (!GitHubApiClient.isLoggedIn(context)) {
                            new MaterialAlertDialogBuilder(context)
                                    .setTitle("Authentication Required")
                                    .setMessage("You must be logged in to GitHub to create a repository automatically.")
                                    .setPositiveButton("Sign In to GitHub", (d, w) -> context.startActivity(new Intent(context, GitHubAuthActivity.class)))
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            if (callback != null) callback.onError("Authentication required. Please sign in to GitHub first.");
                            return;
                        }

                        String repoName = etRepoName.getText().toString().trim();
                        if (TextUtils.isEmpty(repoName)) {
                            if (callback != null) callback.onError("Repository name cannot be empty.");
                            return;
                        }

                        String token = GitHubApiClient.getStoredToken(context);
                        GitHubApiClient client = new GitHubApiClient();
                        client.createRepository(token, repoName, "Created from Sketchware Plus", cbPrivate.isChecked(), new GitHubApiClient.ApiCallback<GitHubApiClient.RepositoryInfo>() {
                            @Override
                            public void onSuccess(GitHubApiClient.RepositoryInfo result) {
                                try {
                                    File gitRepoDir = SketchwareGitSync.getGitRepoDir(scId);
                                    JGitEngine.initRepository(gitRepoDir);
                                    if (callback != null) callback.onSuccess(result.cloneUrlHttp);
                                } catch (Exception e) {
                                    if (callback != null) callback.onError("Failed to init local repo: " + e.getMessage());
                                }
                            }

                            @Override
                            public void onError(String errorMessage) {
                                if (callback != null) callback.onError("GitHub API error: " + errorMessage);
                            }
                        });
                    } else {
                        String remoteUrl = etRemoteUrl.getText().toString().trim();
                        if (TextUtils.isEmpty(remoteUrl)) {
                            if (callback != null) callback.onError("Remote URL cannot be empty.");
                            return;
                        }

                        try {
                            File gitRepoDir = SketchwareGitSync.getGitRepoDir(scId);
                            JGitEngine.initRepository(gitRepoDir);
                            if (callback != null) callback.onSuccess(remoteUrl);
                        } catch (Exception e) {
                            if (callback != null) callback.onError("Failed to init local repo: " + e.getMessage());
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
