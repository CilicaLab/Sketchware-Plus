package sketchware.plus.git.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;

import sketchware.plus.git.SketchwareGitSync;
import sketchware.plus.utility.FileUtil;

public class GitDiffViewerDialog {

    public static void show(Context context, String scId, String filePath, String statusType) {
        File repoDir = SketchwareGitSync.getGitRepoDir(scId);
        File targetFile = new File(repoDir, filePath);

        String content;
        if (targetFile.exists() && targetFile.isFile()) {
            content = FileUtil.readFile(targetFile.getAbsolutePath());
        } else {
            content = "(File deleted or unavailable)";
        }

        ScrollView scrollView = new ScrollView(context);
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 24, 32, 24);

        TextView tvHeader = new TextView(context);
        tvHeader.setText("File: " + filePath + "\nStatus: " + statusType + "\n");
        tvHeader.setTextSize(14);
        layout.addView(tvHeader);

        MaterialCardView cardView = new MaterialCardView(context);
        cardView.setCardElevation(0);
        cardView.setStrokeWidth(2);

        TextView tvContent = new TextView(context);
        tvContent.setPadding(24, 24, 24, 24);
        tvContent.setTypeface(Typeface.MONOSPACE);
        tvContent.setText(content);
        tvContent.setTextIsSelectable(true);
        cardView.addView(tvContent);

        layout.addView(cardView);
        scrollView.addView(layout);

        new MaterialAlertDialogBuilder(context)
                .setTitle("Inspect File Content")
                .setView(scrollView)
                .setPositiveButton("Close", null)
                .show();
    }
}
