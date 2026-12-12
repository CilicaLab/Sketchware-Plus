package sketchware.plus.git.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

import sketchware.plus.git.JGitEngine;
import sketchware.plus.git.SketchwareGitSync;

public class GitBranchDialog {

    public interface BranchCallback {
        void onBranchChanged(String branchName);
    }

    public static void show(Context context, String scId, BranchCallback callback) {
        if (context == null || TextUtils.isEmpty(scId)) return;

        File repoDir = SketchwareGitSync.getGitRepoDir(scId);

        android.widget.ScrollView scrollView = new android.widget.ScrollView(context);
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 24, 32, 24);
        scrollView.addView(layout);

        // 1. Current Branch Overview Card (Material 3)
        MaterialCardView cardCurrentBranch = new MaterialCardView(context);
        cardCurrentBranch.setCardElevation(0);
        cardCurrentBranch.setStrokeWidth(2);
        cardCurrentBranch.setUseCompatPadding(true);

        LinearLayout innerCurrent = new LinearLayout(context);
        innerCurrent.setOrientation(LinearLayout.VERTICAL);
        innerCurrent.setPadding(24, 20, 24, 20);

        TextView tvCurrentHeader = new TextView(context);
        tvCurrentHeader.setText("Current Active Branch:");
        tvCurrentHeader.setTextSize(12);

        TextView tvCurrentValue = new TextView(context);
        tvCurrentValue.setText("Loading...");
        tvCurrentValue.setTextSize(16);
        tvCurrentValue.setTypeface(null, Typeface.BOLD);
        tvCurrentValue.setPadding(0, 4, 0, 0);

        innerCurrent.addView(tvCurrentHeader);
        innerCurrent.addView(tvCurrentValue);
        cardCurrentBranch.addView(innerCurrent);
        layout.addView(cardCurrentBranch);

        ProgressBar progressBar = new ProgressBar(context);
        progressBar.setPadding(0, 16, 0, 16);
        layout.addView(progressBar);

        // 2. Branch List Card (Material 3)
        MaterialCardView cardBranchList = new MaterialCardView(context);
        cardBranchList.setCardElevation(0);
        cardBranchList.setStrokeWidth(2);
        cardBranchList.setUseCompatPadding(true);

        LinearLayout innerList = new LinearLayout(context);
        innerList.setOrientation(LinearLayout.VERTICAL);
        innerList.setPadding(24, 20, 24, 20);

        TextView tvBranchListHeader = new TextView(context);
        tvBranchListHeader.setText("Available Branches (Tap to checkout):");
        tvBranchListHeader.setTextSize(13);
        tvBranchListHeader.setPadding(0, 0, 0, 12);
        innerList.addView(tvBranchListHeader);

        ListView listView = new ListView(context);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 450);
        listView.setLayoutParams(listParams);
        listView.setVisibility(View.GONE);
        innerList.addView(listView);

        cardBranchList.addView(innerList);
        layout.addView(cardBranchList);

        // 3. Create New Branch Card (Material 3)
        MaterialCardView cardCreate = new MaterialCardView(context);
        cardCreate.setCardElevation(0);
        cardCreate.setStrokeWidth(2);
        cardCreate.setUseCompatPadding(true);

        LinearLayout innerCreate = new LinearLayout(context);
        innerCreate.setOrientation(LinearLayout.VERTICAL);
        innerCreate.setPadding(24, 20, 24, 20);

        TextInputLayout tilNewBranch = new TextInputLayout(context, null, com.google.android.material.R.attr.textInputStyle);
        tilNewBranch.setHint("New Branch Name");
        tilNewBranch.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        tilNewBranch.setBoxCornerRadii(16, 16, 16, 16);
        tilNewBranch.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);

        EditText etNewBranch = new EditText(context);
        etNewBranch.setBackground(null);
        etNewBranch.setSingleLine(true);
        etNewBranch.setTextSize(14);
        tilNewBranch.addView(etNewBranch);
        innerCreate.addView(tilNewBranch);

        MaterialButton btnCreateBranch = new MaterialButton(context);
        btnCreateBranch.setText("Create & Checkout Branch");
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnParams.setMargins(0, 16, 0, 0);
        btnCreateBranch.setLayoutParams(btnParams);
        innerCreate.addView(btnCreateBranch);

        cardCreate.addView(innerCreate);
        layout.addView(cardCreate);

        MaterialAlertDialogBuilder dialogBuilder = new MaterialAlertDialogBuilder(context)
                .setTitle("Branch Manager")
                .setView(scrollView)
                .setPositiveButton("Close", null);

        dialogBuilder.show();

        Handler mainHandler = new Handler(Looper.getMainLooper());

        Runnable loadBranches = new Runnable() {
            @Override
            public void run() {
                progressBar.setVisibility(View.VISIBLE);
                listView.setVisibility(View.GONE);

                Executors.newSingleThreadExecutor().execute(() -> {
                    try {
                        List<String> branches = JGitEngine.getBranches(repoDir);
                        String currentBranch = JGitEngine.getCurrentBranch(repoDir);

                        List<BranchItem> items = new ArrayList<>();
                        if (branches != null && !branches.isEmpty()) {
                            for (String b : branches) {
                                items.add(new BranchItem(b, b.equals(currentBranch)));
                            }
                        } else {
                            items.add(new BranchItem("main", true));
                        }

                        mainHandler.post(() -> {
                            progressBar.setVisibility(View.GONE);
                            listView.setVisibility(View.VISIBLE);
                            tvCurrentValue.setText(currentBranch + "  (Active)");

                            BranchAdapter adapter = new BranchAdapter(context, items);
                            listView.setAdapter(adapter);

                            listView.setOnItemClickListener((parent, view, position, id) -> {
                                BranchItem item = items.get(position);
                                if (item.isCurrent) {
                                    Toast.makeText(context, "Already on branch: " + item.name, Toast.LENGTH_SHORT).show();
                                    return;
                                }

                                Executors.newSingleThreadExecutor().execute(() -> {
                                    try {
                                        JGitEngine.checkoutBranch(repoDir, item.name);
                                        mainHandler.post(() -> {
                                            Toast.makeText(context, "Switched to branch: " + item.name, Toast.LENGTH_SHORT).show();
                                            if (callback != null) callback.onBranchChanged(item.name);
                                            run(); // Reload list
                                        });
                                    } catch (Exception e) {
                                        mainHandler.post(() -> Toast.makeText(context, "Failed to switch branch: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                                    }
                                });
                            });
                        });
                    } catch (Exception e) {
                        mainHandler.post(() -> {
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(context, "Error listing branches: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }
                });
            }
        };

        loadBranches.run();

        btnCreateBranch.setOnClickListener(v -> {
            String newBranch = etNewBranch.getText().toString().trim();
            if (TextUtils.isEmpty(newBranch)) {
                Toast.makeText(context, "Please enter a valid branch name", Toast.LENGTH_SHORT).show();
                return;
            }

            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    JGitEngine.createBranch(repoDir, newBranch, true);
                    mainHandler.post(() -> {
                        etNewBranch.setText("");
                        Toast.makeText(context, "Created & switched to branch: " + newBranch, Toast.LENGTH_SHORT).show();
                        if (callback != null) callback.onBranchChanged(newBranch);
                        loadBranches.run();
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> Toast.makeText(context, "Error creating branch: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                }
            });
        });
    }

    private static class BranchItem {
        final String name;
        final boolean isCurrent;

        BranchItem(String name, boolean isCurrent) {
            this.name = name;
            this.isCurrent = isCurrent;
        }
    }

    private static class BranchAdapter extends ArrayAdapter<BranchItem> {
        BranchAdapter(@NonNull Context context, @NonNull List<BranchItem> items) {
            super(context, 0, items);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            LinearLayout row;
            TextView tvName;
            TextView tvStatus;

            if (convertView == null) {
                row = new LinearLayout(getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(24, 20, 24, 20);

                tvName = new TextView(getContext());
                tvName.setTextSize(14);
                LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvName.setLayoutParams(p1);

                tvStatus = new TextView(getContext());
                tvStatus.setTextSize(12);

                row.addView(tvName);
                row.addView(tvStatus);
            } else {
                row = (LinearLayout) convertView;
                tvName = (TextView) row.getChildAt(0);
                tvStatus = (TextView) row.getChildAt(1);
            }

            BranchItem item = getItem(position);
            if (item != null) {
                if (item.isCurrent) {
                    tvName.setText( item.name);
                    tvName.setTypeface(null, Typeface.BOLD);
                    tvStatus.setText("● CURRENT");
                    tvStatus.setTextColor(0xFF2E7D32); // Dark Green
                } else {
                    tvName.setText("   " + item.name);
                    tvName.setTypeface(null, Typeface.NORMAL);
                    tvStatus.setText("Tap to Switch");
                    tvStatus.setTextColor(0xFF757575); // Grey
                }
            }

            return row;
        }
    }
}
