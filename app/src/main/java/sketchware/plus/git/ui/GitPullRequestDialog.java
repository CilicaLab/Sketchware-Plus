package sketchware.plus.git.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import sketchware.plus.git.GitHubApiClient;

public class GitPullRequestDialog {

    public static void show(Context context, String scId, String remoteUrl) {
        if (context == null) return;

        String[] ownerAndRepo = GitHubApiClient.extractOwnerAndRepo(remoteUrl);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 24, 32, 24);

        // What is a Pull Request info card
        MaterialCardView cardInfo = new MaterialCardView(context);
        cardInfo.setCardElevation(0);
        cardInfo.setStrokeWidth(2);
        cardInfo.setUseCompatPadding(true);

        LinearLayout innerInfo = new LinearLayout(context);
        innerInfo.setOrientation(LinearLayout.VERTICAL);
        innerInfo.setPadding(24, 20, 24, 20);

        TextView tvTitleInfo = new TextView(context);
        tvTitleInfo.setText("ℹ️ What is a Pull Request?");
        tvTitleInfo.setTextSize(14);
        tvTitleInfo.setTypeface(null, android.graphics.Typeface.BOLD);
        innerInfo.addView(tvTitleInfo);

        TextView tvDescInfo = new TextView(context);
        tvDescInfo.setText("A Pull Request (PR) proposed code changes from a branch to the main project repository. Teammates can review, comment, and merge updates safely.");
        tvDescInfo.setTextSize(12);
        tvDescInfo.setPadding(0, 6, 0, 0);
        innerInfo.addView(tvDescInfo);

        cardInfo.addView(innerInfo);
        layout.addView(cardInfo);

        if (ownerAndRepo == null || ownerAndRepo.length < 2) {
            TextView tvError = new TextView(context);
            tvError.setText("No GitHub repository linked. Please initialize Git and connect a remote URL to view Pull Requests.");
            tvError.setPadding(0, 16, 0, 16);
            layout.addView(tvError);

            new MaterialAlertDialogBuilder(context)
                    .setTitle("Pull Request Information")
                    .setView(layout)
                    .setPositiveButton("Close", null)
                    .show();
            return;
        }

        String owner = ownerAndRepo[0];
        String repo = ownerAndRepo[1];

        TextView tvSub = new TextView(context);
        tvSub.setText("Repository: " + owner + "/" + repo);
        tvSub.setPadding(0, 8, 0, 12);
        tvSub.setTextSize(13);
        layout.addView(tvSub);

        ProgressBar progressBar = new ProgressBar(context);
        layout.addView(progressBar);

        ListView listView = new ListView(context);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 600);
        listView.setLayoutParams(listParams);
        listView.setVisibility(View.GONE);
        layout.addView(listView);

        MaterialAlertDialogBuilder mainDialog = new MaterialAlertDialogBuilder(context)
                .setTitle("Pull Requests (" + owner + "/" + repo + ")")
                .setView(layout)
                .setPositiveButton("Close", null);

        mainDialog.show();

        String token = GitHubApiClient.getStoredToken(context);
        GitHubApiClient client = new GitHubApiClient();
        client.fetchPullRequests(token, owner, repo, new GitHubApiClient.ApiCallback<List<GitHubApiClient.PullRequestInfo>>() {
            @Override
            public void onSuccess(List<GitHubApiClient.PullRequestInfo> result) {
                progressBar.setVisibility(View.GONE);
                listView.setVisibility(View.VISIBLE);

                List<String> displayItems = new ArrayList<>();
                if (result != null && !result.isEmpty()) {
                    for (GitHubApiClient.PullRequestInfo pr : result) {
                        String stateBadge = "OPEN".equalsIgnoreCase(pr.state) ? "[OPEN]" : "[CLOSED]";
                        displayItems.add(stateBadge + " #" + pr.number + ": " + pr.title + "\nBy @" + pr.author + " (" + pr.headBranch + " -> " + pr.baseBranch + ")");
                    }
                } else {
                    displayItems.add("No open or recent Pull Requests found.");
                }

                ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, displayItems);
                listView.setAdapter(adapter);

                listView.setOnItemClickListener((parent, view, position, id) -> {
                    if (result != null && position < result.size()) {
                        showPrDetails(context, result.get(position));
                    }
                });
            }

            @Override
            public void onError(String errorMessage) {
                progressBar.setVisibility(View.GONE);
                Toast.makeText(context, "Failed to load PRs: " + errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static void showPrDetails(Context context, GitHubApiClient.PullRequestInfo pr) {
        ScrollView scrollView = new ScrollView(context);
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 24, 32, 24);

        TextView tvTitle = new TextView(context);
        tvTitle.setText("#" + pr.number + " " + pr.title);
        tvTitle.setTextSize(16);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(tvTitle);

        TextView tvMeta = new TextView(context);
        tvMeta.setText("Author: @" + pr.author + "\nStatus: " + pr.state.toUpperCase() + "\nBranches: " + pr.headBranch + " ➔ " + pr.baseBranch + "\nCreated: " + pr.createdAt);
        tvMeta.setPadding(0, 12, 0, 16);
        tvMeta.setTextSize(13);
        layout.addView(tvMeta);

        MaterialCardView cardBody = new MaterialCardView(context);
        cardBody.setCardElevation(0);
        cardBody.setStrokeWidth(2);

        TextView tvBody = new TextView(context);
        tvBody.setPadding(24, 24, 24, 24);
        tvBody.setText(TextUtils.isEmpty(pr.body) ? "(No description provided)" : pr.body);
        cardBody.addView(tvBody);
        layout.addView(cardBody);

        LinearLayout rowButtons = new LinearLayout(context);
        rowButtons.setOrientation(LinearLayout.HORIZONTAL);
        rowButtons.setPadding(0, 24, 0, 0);

        MaterialButton btnOpenBrowser = new MaterialButton(context);
        btnOpenBrowser.setText("Open in GitHub");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p1.setMarginEnd(8);
        btnOpenBrowser.setLayoutParams(p1);
        rowButtons.addView(btnOpenBrowser);

        MaterialButton btnCopyLink = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnCopyLink.setText("Copy Link");
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnCopyLink.setLayoutParams(p2);
        rowButtons.addView(btnCopyLink);

        layout.addView(rowButtons);
        scrollView.addView(layout);

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("Pull Request Details")
                .setView(scrollView)
                .setPositiveButton("Close", null);

        dialog.show();

        btnOpenBrowser.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(pr.htmlUrl)) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(pr.htmlUrl));
                    context.startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(context, "Could not open browser: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnCopyLink.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(pr.htmlUrl)) {
                ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("PR Link", pr.htmlUrl);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(context, "PR Link copied to clipboard!", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
