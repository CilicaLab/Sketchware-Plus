package sketchware.plus.git.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

import sketchware.plus.git.JGitEngine;
import sketchware.plus.git.SketchwareGitSync;

public class GitLogDialog {

    public static void show(Context context, String scId) {
        if (context == null || scId == null || scId.isEmpty()) return;

        File repoDir = SketchwareGitSync.getGitRepoDir(scId);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 16);

        ProgressBar progressBar = new ProgressBar(context);
        progressBar.setPadding(0, 16, 0, 16);
        layout.addView(progressBar);

        TextView tvHeader = new TextView(context);
        tvHeader.setText("Recent Commit Log (Tap any commit for full details):");
        tvHeader.setTextSize(13);
        tvHeader.setPadding(8, 0, 8, 12);
        tvHeader.setVisibility(View.GONE);
        layout.addView(tvHeader);

        ListView listView = new ListView(context);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 650);
        listView.setLayoutParams(listParams);
        listView.setVisibility(View.GONE);
        layout.addView(listView);

        MaterialAlertDialogBuilder dialogBuilder = new MaterialAlertDialogBuilder(context)
                .setTitle("Commit History")
                .setView(layout)
                .setPositiveButton("Close", null);

        dialogBuilder.show();

        Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                List<JGitEngine.CommitInfo> commits = JGitEngine.getCommitHistory(repoDir, 50);
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault());

                mainHandler.post(() -> {
                    progressBar.setVisibility(View.GONE);
                    if (commits != null && !commits.isEmpty()) {
                        tvHeader.setVisibility(View.VISIBLE);
                        listView.setVisibility(View.VISIBLE);

                        CommitAdapter adapter = new CommitAdapter(context, commits);
                        listView.setAdapter(adapter);

                        listView.setOnItemClickListener((parent, view1, position, id) -> {
                            JGitEngine.CommitInfo item = commits.get(position);
                            String dateStr = sdf.format(new Date(item.commitTimeSec * 1000L));
                            String details = "Commit Hash:\n" + item.hash + "\n\n" +
                                    "Author:\n" + item.authorName + "\n\n" +
                                    "Date:\n" + dateStr + "\n\n" +
                                    "Message:\n" + (item.fullMessage != null && !item.fullMessage.isEmpty() ? item.fullMessage : item.shortMessage);

                            new MaterialAlertDialogBuilder(context)
                                    .setTitle("Commit Details")
                                    .setMessage(details)
                                    .setPositiveButton("OK", null)
                                    .show();
                        });
                    } else {
                        TextView tvEmpty = new TextView(context);
                        tvEmpty.setText("No commit history found.");
                        tvEmpty.setTextSize(14);
                        tvEmpty.setPadding(16, 24, 16, 24);
                        layout.addView(tvEmpty);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(context, "Error reading commit log: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private static class CommitAdapter extends ArrayAdapter<JGitEngine.CommitInfo> {
        private final SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault());

        CommitAdapter(@NonNull Context context, @NonNull List<JGitEngine.CommitInfo> items) {
            super(context, 0, items);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            MaterialCardView card;
            TextView tvMessage;
            TextView tvAuthorDate;
            TextView tvHashBadge;

            if (convertView == null) {
                card = new MaterialCardView(getContext());
                card.setCardElevation(0);
                card.setStrokeWidth(2);
                card.setUseCompatPadding(true);

                LinearLayout inner = new LinearLayout(getContext());
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(24, 20, 24, 20);

                LinearLayout topRow = new LinearLayout(getContext());
                topRow.setOrientation(LinearLayout.HORIZONTAL);

                tvMessage = new TextView(getContext());
                tvMessage.setTextSize(14);
                tvMessage.setTypeface(null, Typeface.BOLD);
                LinearLayout.LayoutParams pMsg = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvMessage.setLayoutParams(pMsg);
                topRow.addView(tvMessage);

                tvHashBadge = new TextView(getContext());
                tvHashBadge.setTextSize(11);
                tvHashBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                tvHashBadge.setPadding(12, 4, 12, 4);
                tvHashBadge.setTextColor(0xFF1565C0);
                topRow.addView(tvHashBadge);

                inner.addView(topRow);

                tvAuthorDate = new TextView(getContext());
                tvAuthorDate.setTextSize(12);
                tvAuthorDate.setTextColor(0xFF616161);
                tvAuthorDate.setPadding(0, 8, 0, 0);
                inner.addView(tvAuthorDate);

                card.addView(inner);
            } else {
                card = (MaterialCardView) convertView;
                LinearLayout inner = (LinearLayout) card.getChildAt(0);
                LinearLayout topRow = (LinearLayout) inner.getChildAt(0);
                tvMessage = (TextView) topRow.getChildAt(0);
                tvHashBadge = (TextView) topRow.getChildAt(1);
                tvAuthorDate = (TextView) inner.getChildAt(1);
            }

            JGitEngine.CommitInfo item = getItem(position);
            if (item != null) {
                String hashShort = item.hash != null && item.hash.length() >= 7 ? item.hash.substring(0, 7) : item.hash;
                tvHashBadge.setText(hashShort);
                tvMessage.setText(item.shortMessage != null && !item.shortMessage.isEmpty() ? item.shortMessage : "No commit message");

                String dateStr = sdf.format(new Date(item.commitTimeSec * 1000L));
                String author = item.authorName != null && !item.authorName.isEmpty() ? item.authorName : "Unknown";
                tvAuthorDate.setText("By " + author + " • " + dateStr);
            }

            return card;
        }
    }
}
