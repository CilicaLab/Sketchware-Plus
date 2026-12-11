package sketchware.plus.git.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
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
        layout.setPadding(32, 24, 32, 24);

        ProgressBar progressBar = new ProgressBar(context);
        layout.addView(progressBar);

        ListView listView = new ListView(context);
        listView.setVisibility(View.GONE);
        layout.addView(listView);

        MaterialAlertDialogBuilder dialogBuilder = new MaterialAlertDialogBuilder(context)
                .setTitle("Git Commit Log")
                .setView(layout)
                .setPositiveButton("Close", null);

        dialogBuilder.show();

        Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                List<JGitEngine.CommitInfo> commits = JGitEngine.getCommitHistory(repoDir, 50);
                List<String> displayList = new ArrayList<>();
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

                if (commits != null && !commits.isEmpty()) {
                    for (JGitEngine.CommitInfo c : commits) {
                        String hashShort = c.hash != null && c.hash.length() >= 7 ? c.hash.substring(0, 7) : c.hash;
                        String dateStr = sdf.format(new Date(c.commitTimeSec * 1000L));
                        displayList.add(hashShort + " - " + c.shortMessage + "\nBy " + c.authorName + " on " + dateStr);
                    }
                } else {
                    displayList.add("No commits found.");
                }

                mainHandler.post(() -> {
                    progressBar.setVisibility(View.GONE);
                    listView.setVisibility(View.VISIBLE);
                    ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, displayList);
                    listView.setAdapter(adapter);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(context, "Error reading commit log: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }
}
