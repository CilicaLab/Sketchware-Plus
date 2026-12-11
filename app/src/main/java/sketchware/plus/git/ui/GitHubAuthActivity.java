package sketchware.plus.git.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import sketchware.plus.R;
import sketchware.plus.git.GitHubApiClient;

public class GitHubAuthActivity extends AppCompatActivity {

    private EditText etToken;
    private EditText etUsername;
    private EditText etEmail;
    private MaterialButton btnGenerateToken;
    private MaterialButton btnSave;
    private MaterialButton btnClear;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private GitHubApiClient apiClient;
    private Handler mainHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Prevent screenshots or screen recordings on this token activity
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);

        apiClient = new GitHubApiClient();
        mainHandler = new Handler(Looper.getMainLooper());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // M3 Top App Bar
        AppBarLayout appBarLayout = new AppBarLayout(this);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("GitHub Account Settings");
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
        content.setPadding(48, 32, 48, 48);

        // Account Status Card (Material 3)
        MaterialCardView cardStatus = new MaterialCardView(this);
        cardStatus.setCardElevation(0);
        cardStatus.setStrokeWidth(2);
        cardStatus.setUseCompatPadding(true);

        LinearLayout cardInner = new LinearLayout(this);
        cardInner.setOrientation(LinearLayout.VERTICAL);
        cardInner.setPadding(32, 24, 32, 24);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(16);
        cardInner.addView(tvStatus);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        cardInner.addView(progressBar);

        cardStatus.addView(cardInner);
        content.addView(cardStatus);

        // Quick Token Generator Tonal Button
        btnGenerateToken = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnGenerateToken.setText("1-Tap Generate Token on GitHub");
        btnGenerateToken.setIconResource(R.drawable.ic_github);
        btnGenerateToken.setPadding(0, 24, 0, 24);
        content.addView(btnGenerateToken);

        TextView tvHelpText = new TextView(this);
        tvHelpText.setText("\nPaste your Personal Access Token (PAT) below:\n");
        tvHelpText.setTextSize(14);
        content.addView(tvHelpText);

        // Outlined Text Fields with Password Masking & Toggle
        TextInputLayout tilToken = new TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle);
        tilToken.setHint("Personal Access Token (ghp_... or github_pat_...)");
        tilToken.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        tilToken.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        etToken = new EditText(this);
        etToken.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tilToken.addView(etToken);
        content.addView(tilToken);

        TextInputLayout tilUsername = new TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle);
        tilUsername.setHint("Git User Name (Optional)");
        tilUsername.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        etUsername = new EditText(this);
        tilUsername.addView(etUsername);
        content.addView(tilUsername);

        TextInputLayout tilEmail = new TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle);
        tilEmail.setHint("Git Commit Email (Optional)");
        tilEmail.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        etEmail = new EditText(this);
        tilEmail.addView(etEmail);
        content.addView(tilEmail);

        // Action Buttons
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.VERTICAL);
        btnRow.setPadding(0, 32, 0, 0);

        btnSave = new MaterialButton(this);
        btnSave.setText("Save & Verify Token");
        btnRow.addView(btnSave);

        btnClear = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClear.setText("Sign Out");
        btnRow.addView(btnClear);

        content.addView(btnRow);
        scrollView.addView(content);
        root.addView(scrollView);

        setContentView(root);

        loadCurrentStatus();

        btnGenerateToken.setOnClickListener(v -> openGitHubTokenGenerator());
        btnSave.setOnClickListener(v -> saveAndVerifyToken());
        btnClear.setOnClickListener(v -> {
            GitHubApiClient.clearCredentials(this);
            loadCurrentStatus();
            Toast.makeText(this, "Signed out of GitHub", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkClipboardForToken();
    }

    private void checkClipboardForToken() {
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip() && clipboard.getPrimaryClip() != null) {
                ClipData.Item item = clipboard.getPrimaryClip().getItemAt(0);
                if (item != null && item.getText() != null) {
                    String clipText = item.getText().toString().trim();
                    if ((clipText.startsWith("ghp_") || clipText.startsWith("github_pat_")) && etToken.getText().toString().isEmpty()) {
                        etToken.setText(clipText);
                        Toast.makeText(this, "Detected GitHub Token on clipboard! Auto-pasted.", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void loadCurrentStatus() {
        String token = GitHubApiClient.getStoredToken(this);
        String username = GitHubApiClient.getStoredUsername(this);
        String email = GitHubApiClient.getStoredEmail(this);

        etToken.setText(token);
        etUsername.setText(username);
        etEmail.setText(email);

        if (GitHubApiClient.isLoggedIn(this)) {
            tvStatus.setText("Status: Signed in as " + (username.isEmpty() ? "GitHub User" : username));
        } else {
            tvStatus.setText("Status: Not signed in");
        }
    }

    private void openGitHubTokenGenerator() {
        String url = "https://github.com/settings/tokens/new?scopes=repo,user&description=Sketchware%20Plus";
        new MaterialAlertDialogBuilder(this)
                .setTitle("Generate Personal Access Token")
                .setMessage("Opening GitHub in your browser with 'repo' and 'user' permissions pre-selected.\n\n1. Tap 'Generate token' on GitHub\n2. Copy the generated token\n3. Return to Sketchware Plus to auto-paste and verify")
                .setPositiveButton("Open GitHub", (d, w) -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveAndVerifyToken() {
        String token = etToken.getText().toString().trim();
        String username = etUsername.getText().toString().trim();
        String email = etEmail.getText().toString().trim();

        if (token.isEmpty()) {
            Toast.makeText(this, "Please enter a valid GitHub token", Toast.LENGTH_SHORT).show();
            return;
        }

        btnSave.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        tvStatus.setText("Status: Verifying token with GitHub...");

        apiClient.fetchUserProfile(token, new GitHubApiClient.ApiCallback<GitHubApiClient.GitHubUser>() {
            @Override
            public void onSuccess(GitHubApiClient.GitHubUser user) {
                mainHandler.post(() -> {
                    btnSave.setEnabled(true);
                    progressBar.setVisibility(View.GONE);
                    String finalUsername = username.isEmpty() ? user.login : username;
                    String finalEmail = email.isEmpty() ? (user.email != null ? user.email : "") : email;

                    GitHubApiClient.saveCredentials(GitHubAuthActivity.this, token, finalUsername, finalEmail);
                    loadCurrentStatus();
                    Toast.makeText(GitHubAuthActivity.this, "Successfully verified as " + user.login, Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String errorMessage) {
                mainHandler.post(() -> {
                    btnSave.setEnabled(true);
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText("Verification failed: " + errorMessage);
                    Toast.makeText(GitHubAuthActivity.this, "Verification failed: " + errorMessage, Toast.LENGTH_LONG).show();
                });
            }
        });
    }
}
