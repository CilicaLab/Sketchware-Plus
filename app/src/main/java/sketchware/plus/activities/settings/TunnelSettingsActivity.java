package sketchware.plus.activities.settings;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import sketchware.plus.R;
import sketchware.plus.ai.mcp.McpServer;
import sketchware.plus.ai.mcp.McpService;
import sketchware.plus.ai.mcp.TunnelManager;

public class TunnelSettingsActivity extends BaseAppCompatActivity implements TunnelManager.Listener {

    private static final String STATE_HEADER_VISIBLE = "is_header_visible";
    private static final String STATE_CLAUDE_EXPANDED = "is_claude_expanded";
    private static final String NGROK_DASHBOARD_URL = "https://dashboard.ngrok.com/get-started/your-authtoken";

    private AppBarLayout appBarLayout;
    private Toolbar toolbar;
    private NestedScrollView scrollView;

    private MaterialCardView cardStatus;
    private View viewStatusDot;
    private TextView tvStatusText;
    private MaterialButton btnRetry;
    private LinearProgressIndicator progressIndicator;

    private MaterialButtonToggleGroup toggleProvider;
    private MaterialButton btnProviderCloudflare;
    private MaterialButton btnProviderNgrok;

    private MaterialCardView cardNgrok;
    private TextInputLayout tilNgrokToken;
    private TextInputEditText etNgrokToken;
    private TextInputLayout tilNgrokDomain;
    private TextInputEditText etNgrokDomain;
    private MaterialButton btnGetNgrokDashboard;
    private MaterialButton btnNgrokTutorial;
    private MaterialButtonToggleGroup toggleAutostart;
    private MaterialButton btnAutostartOff;
    private MaterialButton btnAutostartApp;
    private MaterialButton btnAutostartProject;

    private MaterialCardView cardConnection;
    private TextView tvMcpUrl;
    private MaterialButton btnCopyUrl;
    private TextView tvHeaderValue;
    private MaterialButton btnToggleHeaderVisibility;
    private MaterialButton btnCopyHeader;
    private MaterialButton btnRegenerateKey;

    private MaterialCardView cardHowToConnect;
    private LinearLayout layoutHowToHeader;
    private LinearLayout layoutHowToContent;
    private ImageView ivExpandIcon;

    private MaterialButton btnToggleTunnel;

    private boolean isHeaderVisible = false;
    private boolean isClaudeExpanded = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tunnel_settings);

        initViews();
        setupWindowInsets();

        if (savedInstanceState != null) {
            isHeaderVisible = savedInstanceState.getBoolean(STATE_HEADER_VISIBLE, false);
            isClaudeExpanded = savedInstanceState.getBoolean(STATE_CLAUDE_EXPANDED, false);
        }

        setupToolbar();
        loadSavedSettings();
        setupListeners();
        updateClaudeExpandableState();

        TunnelManager.getInstance().addListener(this);
        updateTunnelStatusUi(
                TunnelManager.getInstance().isRunning(),
                TunnelManager.getInstance().getStatusText(),
                TunnelManager.getInstance().getPublicBaseUrl()
        );
        updateSecureFlag();
    }

    private void initViews() {
        appBarLayout = findViewById(R.id.app_bar_layout);
        toolbar = findViewById(R.id.toolbar);
        scrollView = findViewById(R.id.scroll_view);

        cardStatus = findViewById(R.id.card_status);
        viewStatusDot = findViewById(R.id.view_status_dot);
        tvStatusText = findViewById(R.id.tv_status_text);
        btnRetry = findViewById(R.id.btn_retry);
        progressIndicator = findViewById(R.id.progress_indicator);

        toggleProvider = findViewById(R.id.toggle_provider);
        btnProviderCloudflare = findViewById(R.id.btn_provider_cloudflare);
        btnProviderNgrok = findViewById(R.id.btn_provider_ngrok);

        cardNgrok = findViewById(R.id.card_ngrok);
        tilNgrokToken = findViewById(R.id.til_ngrok_token);
        etNgrokToken = findViewById(R.id.et_ngrok_token);
        tilNgrokDomain = findViewById(R.id.til_ngrok_domain);
        etNgrokDomain = findViewById(R.id.et_ngrok_domain);
        btnGetNgrokDashboard = findViewById(R.id.btn_get_ngrok_dashboard);
        btnNgrokTutorial = findViewById(R.id.btn_ngrok_tutorial);
        toggleAutostart = findViewById(R.id.toggle_autostart);
        btnAutostartOff = findViewById(R.id.btn_autostart_off);
        btnAutostartApp = findViewById(R.id.btn_autostart_app);
        btnAutostartProject = findViewById(R.id.btn_autostart_project);

        cardConnection = findViewById(R.id.card_connection);
        tvMcpUrl = findViewById(R.id.tv_mcp_url);
        btnCopyUrl = findViewById(R.id.btn_copy_url);
        tvHeaderValue = findViewById(R.id.tv_header_value);
        btnToggleHeaderVisibility = findViewById(R.id.btn_toggle_header_visibility);
        btnCopyHeader = findViewById(R.id.btn_copy_header);
        btnRegenerateKey = findViewById(R.id.btn_regenerate_key);

        cardHowToConnect = findViewById(R.id.card_how_to_connect);
        layoutHowToHeader = findViewById(R.id.layout_how_to_header);
        layoutHowToContent = findViewById(R.id.layout_how_to_content);
        ivExpandIcon = findViewById(R.id.iv_expand_icon);

        btnToggleTunnel = findViewById(R.id.btn_toggle_tunnel);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_HEADER_VISIBLE, isHeaderVisible);
        outState.putBoolean(STATE_CLAUDE_EXPANDED, isClaudeExpanded);
    }

    @Override
    public void onDestroy() {
        TunnelManager.getInstance().removeListener(this);
        super.onDestroy();
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(appBarLayout, (v, i) -> {
            Insets insets = i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(insets.left, insets.top, insets.right, 0);
            return i;
        });

        ViewCompat.setOnApplyWindowInsetsListener(scrollView, (v, i) -> {
            Insets insets = i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(insets.left, 0, insets.right, insets.bottom);
            return i;
        });
    }

    private void setupToolbar() {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("MCP Tunnel");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
    }

    private void loadSavedSettings() {
        TunnelManager tm = TunnelManager.getInstance();
        toggleProvider.check(R.id.btn_provider_ngrok);
        cardNgrok.setVisibility(View.VISIBLE);

        String savedToken = tm.getNgrokTokenDecrypted(this);
        String savedDomain = tm.getNgrokDomain(this);
        etNgrokToken.setText(savedToken);
        etNgrokDomain.setText(savedDomain);

        String autoStartMode = tm.getNgrokAutoStartMode(this);
        if (TunnelManager.AUTOSTART_APP.equalsIgnoreCase(autoStartMode)) {
            toggleAutostart.check(R.id.btn_autostart_app);
        } else if (TunnelManager.AUTOSTART_PROJECT.equalsIgnoreCase(autoStartMode)) {
            toggleAutostart.check(R.id.btn_autostart_project);
        } else {
            toggleAutostart.check(R.id.btn_autostart_off);
        }

        tm.getOrCreateBearerKeyDecrypted(this);
    }

    private void setupListeners() {
        toggleProvider.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                if (checkedId == R.id.btn_provider_cloudflare) {
                    showCloudflareUnavailableDialog();
                    return;
                }
                boolean isNgrok = checkedId == R.id.btn_provider_ngrok;
                cardNgrok.setVisibility(isNgrok ? View.VISIBLE : View.GONE);
                saveCurrentSettings();
            }
        });

        toggleAutostart.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                saveCurrentSettings();
            }
        });

        TextWatcher clearErrorWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilNgrokToken.setError(null);
                tilNgrokDomain.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        };

        etNgrokToken.addTextChangedListener(clearErrorWatcher);
        etNgrokDomain.addTextChangedListener(clearErrorWatcher);

        tilNgrokToken.setEndIconOnClickListener(v -> {
            if (etNgrokToken != null) {
                int selection = etNgrokToken.getSelectionEnd();
                if (etNgrokToken.getTransformationMethod() instanceof PasswordTransformationMethod) {
                    etNgrokToken.setTransformationMethod(null);
                } else {
                    etNgrokToken.setTransformationMethod(PasswordTransformationMethod.getInstance());
                }
                if (selection >= 0) {
                    etNgrokToken.setSelection(selection);
                }
                updateSecureFlag();
            }
        });

        etNgrokDomain.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                String raw = etNgrokDomain.getText() != null ? etNgrokDomain.getText().toString() : "";
                String cleaned = TunnelManager.cleanDomain(raw);
                if (!raw.equals(cleaned)) {
                    etNgrokDomain.setText(cleaned);
                }
            }
        });

        btnGetNgrokDashboard.setOnClickListener(v -> {
            try {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(NGROK_DASHBOARD_URL));
                startActivity(browserIntent);
            } catch (Exception e) {
                Toast.makeText(this, "Unable to open browser", Toast.LENGTH_SHORT).show();
            }
        });

        btnNgrokTutorial.setOnClickListener(v -> showNgrokTutorialDialog());

        btnCopyUrl.setOnClickListener(v -> {
            String url = tvMcpUrl.getText().toString();
            copyToClipboard("MCP URL", url);
        });

        btnToggleHeaderVisibility.setOnClickListener(v -> {
            isHeaderVisible = !isHeaderVisible;
            updateHeaderValueDisplay();
        });

        btnCopyHeader.setOnClickListener(v -> {
            String key = TunnelManager.getInstance().getBearerKeyDecrypted(this);
            copyToClipboard("Access Token", key);
        });

        btnRegenerateKey.setOnClickListener(v -> showRegenerateKeyConfirmation());

        layoutHowToHeader.setOnClickListener(v -> {
            isClaudeExpanded = !isClaudeExpanded;
            updateClaudeExpandableState();
        });

        btnToggleTunnel.setOnClickListener(v -> handleToggleTunnelClick());
        btnRetry.setOnClickListener(v -> handleToggleTunnelClick());
    }

    private void updateClaudeExpandableState() {
        layoutHowToContent.setVisibility(isClaudeExpanded ? View.VISIBLE : View.GONE);
        ivExpandIcon.setImageResource(isClaudeExpanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
    }

    private boolean isNgrokSelected() {
        return toggleProvider.getCheckedButtonId() == R.id.btn_provider_ngrok;
    }

    private boolean validateInputs() {
        if (isNgrokSelected()) {
            String token = etNgrokToken.getText() != null ? etNgrokToken.getText().toString().trim() : "";
            String rawDomain = etNgrokDomain.getText() != null ? etNgrokDomain.getText().toString() : "";
            String domain = TunnelManager.cleanDomain(rawDomain);

            boolean isValid = true;
            if (token.isEmpty()) {
                tilNgrokToken.setError("Authtoken is required");
                isValid = false;
            } else {
                tilNgrokToken.setError(null);
            }

            if (domain.isEmpty()) {
                tilNgrokDomain.setError("Dev domain is required");
                isValid = false;
            } else {
                tilNgrokDomain.setError(null);
            }

            return isValid;
        }
        return true;
    }

    private String getSelectedAutoStartMode() {
        int checkedId = toggleAutostart.getCheckedButtonId();
        if (checkedId == R.id.btn_autostart_app) {
            return TunnelManager.AUTOSTART_APP;
        } else if (checkedId == R.id.btn_autostart_project) {
            return TunnelManager.AUTOSTART_PROJECT;
        }
        return TunnelManager.AUTOSTART_OFF;
    }

    private void saveCurrentSettings() {
        String provider = isNgrokSelected() ? "ngrok" : "cloudflare";
        String token = etNgrokToken.getText() != null ? etNgrokToken.getText().toString().trim() : "";
        String rawDomain = etNgrokDomain.getText() != null ? etNgrokDomain.getText().toString() : "";
        String domain = TunnelManager.cleanDomain(rawDomain);
        String autoStartMode = getSelectedAutoStartMode();
        TunnelManager.getInstance().saveSettings(this, provider, token, domain, autoStartMode);
    }

    private void handleToggleTunnelClick() {
        TunnelManager tm = TunnelManager.getInstance();
        boolean active = tm.isRunning() || "Starting...".equals(tm.getStatusText()) || tm.getStatusText().startsWith("Connecting");

        if (active) {
            stopTunnelService();
        } else {
            if (isNgrokSelected()) {
                String abis = java.util.Arrays.toString(android.os.Build.SUPPORTED_ABIS);
                boolean is64Bit = abis.contains("arm64-v8a") || abis.contains("x86_64");
                if (!is64Bit) {
                    new MaterialAlertDialogBuilder(this)
                            .setIcon(R.drawable.ic_mtrl_warning)
                            .setTitle("Device Not Supported")
                            .setMessage("ngrok tunneling requires a 64-bit device (arm64-v8a or x86_64).")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
            }
            if (!validateInputs()) {
                return;
            }
            saveCurrentSettings();
            startTunnelService();
        }
    }

    private void startTunnelService() {
        Intent serviceIntent = new Intent(this, McpService.class);
        serviceIntent.setAction(McpService.ACTION_START);
        serviceIntent.putExtra(McpService.EXTRA_SC_ID, "system");
        serviceIntent.putExtra(McpService.EXTRA_PORT, McpServer.DEFAULT_PORT);
        String key = TunnelManager.getInstance().getOrCreateBearerKeyDecrypted(this);
        serviceIntent.putExtra(McpService.EXTRA_API_KEY, key);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    private void stopTunnelService() {
        Intent serviceIntent = new Intent(this, McpService.class);
        serviceIntent.setAction(McpService.ACTION_STOP);
        startService(serviceIntent);
        TunnelManager.getInstance().stop();
    }

    private void showCloudflareUnavailableDialog() {
        new MaterialAlertDialogBuilder(this)
                .setIcon(R.drawable.ic_mtrl_warning)
                .setTitle("Cloudflare Unavailable")
                .setMessage("Cloudflare Quick Tunnels cannot currently run natively on Android because the official `cloudflared` binary is built for standard Linux (glibc/musl) and is incompatible with Android's Bionic runtime and SELinux security policies.\n\nPlease use **ngrok**, which is fully supported via a native Android binary.")
                .setPositiveButton("Got it", (dialog, which) -> toggleProvider.check(R.id.btn_provider_ngrok))
                .setOnCancelListener(dialog -> toggleProvider.check(R.id.btn_provider_ngrok))
                .show();
    }

    private void showNgrokTutorialDialog() {
        String[] imageFiles = new String[]{
                "ngrok_tutorial/one.jpg",
                "ngrok_tutorial/two.jpg",
                "ngrok_tutorial/three.jpg",
                "ngrok_tutorial/four.jpg",
                "ngrok_tutorial/five.jpg"
        };
        final int[] step = {0};

        View view = android.view.LayoutInflater.from(this).inflate(R.layout.dialog_ngrok_tutorial, null, false);
        TextView tvStep = view.findViewById(R.id.tv_step_indicator);
        ImageView ivImage = view.findViewById(R.id.iv_tutorial_image);
        MaterialButton btnPrev = view.findViewById(R.id.btn_prev);
        MaterialButton btnNext = view.findViewById(R.id.btn_next);
        MaterialButton btnOpenDashboard = view.findViewById(R.id.btn_open_dashboard);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(view)
                .setPositiveButton("Close", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                );
            }
        });

        Runnable updateStep = () -> {
            tvStep.setText("Step " + (step[0] + 1) + " of " + imageFiles.length);
            btnPrev.setEnabled(step[0] > 0);
            btnNext.setEnabled(step[0] < imageFiles.length - 1);
            try (java.io.InputStream is = getAssets().open(imageFiles[step[0]])) {
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
                ivImage.setImageBitmap(bmp);
            } catch (Exception e) {
                ivImage.setImageDrawable(null);
            }
        };

        btnPrev.setOnClickListener(v -> {
            if (step[0] > 0) {
                step[0]--;
                updateStep.run();
            }
        });

        btnNext.setOnClickListener(v -> {
            if (step[0] < imageFiles.length - 1) {
                step[0]++;
                updateStep.run();
            }
        });

        btnOpenDashboard.setOnClickListener(v -> {
            try {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(NGROK_DASHBOARD_URL));
                startActivity(browserIntent);
            } catch (Exception e) {
                Toast.makeText(this, "Unable to open browser", Toast.LENGTH_SHORT).show();
            }
        });

        updateStep.run();
        dialog.show();
    }

    private void showRegenerateKeyConfirmation() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Regenerate MCP Key?")
                .setMessage("This will invalidate any active connection with your AI assistant. Are you sure you want to generate a new key?")
                .setPositiveButton("Regenerate", (dialog, which) -> {
                    String newKey = TunnelManager.getInstance().generateNewBearerKey(this);
                    McpServer.getInstance().onApiKeyChanged(newKey);
                    updateHeaderValueDisplay();
                    Toast.makeText(this, "MCP Key regenerated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateHeaderValueDisplay() {
        String key = TunnelManager.getInstance().getBearerKeyDecrypted(this);
        if (isHeaderVisible) {
            tvHeaderValue.setText("Bearer " + key);
            btnToggleHeaderVisibility.setIconResource(R.drawable.ic_visibility_off);
        } else {
            tvHeaderValue.setText("Bearer ••••••••••••");
            btnToggleHeaderVisibility.setIconResource(R.drawable.ic_visibility);
        }
        updateSecureFlag();
    }

    private boolean isNgrokTokenRevealed() {
        if (etNgrokToken == null) {
            return false;
        }
        return !(etNgrokToken.getTransformationMethod() instanceof PasswordTransformationMethod);
    }

    private void updateSecureFlag() {
        boolean isNgrokTokenRevealed = isNgrokTokenRevealed();
        boolean isHeaderTokenRevealed = isHeaderVisible;

        if (isNgrokTokenRevealed || isHeaderTokenRevealed) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText(label, text);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, label + " copied to clipboard", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateTunnelControlsEnabled(boolean isRunningOrStarting) {
        boolean enabled = !isRunningOrStarting;
        toggleProvider.setEnabled(enabled);
        btnProviderCloudflare.setEnabled(enabled);
        btnProviderNgrok.setEnabled(enabled);
        etNgrokToken.setEnabled(enabled);
        etNgrokDomain.setEnabled(enabled);
    }

    private void updateTunnelStatusUi(boolean running, String statusText, String publicBaseUrl) {
        boolean isStarting = running && (publicBaseUrl == null || publicBaseUrl.isEmpty() || statusText.startsWith("Connecting") || statusText.startsWith("Setting up") || statusText.startsWith("Generating"));
        boolean isConnected = running && publicBaseUrl != null && !publicBaseUrl.isEmpty() && !isStarting;
        boolean isError = !running && statusText != null && (statusText.contains("failed") || statusText.contains("error") || statusText.contains("Error"));

        updateTunnelControlsEnabled(running || isStarting);

        if (isStarting) {
            viewStatusDot.setBackgroundResource(R.drawable.shape_status_dot_starting);
            tvStatusText.setText(statusText != null ? statusText : "Starting...");
            progressIndicator.setVisibility(View.VISIBLE);
            btnRetry.setVisibility(View.GONE);
            cardConnection.setVisibility(View.GONE);
            btnToggleTunnel.setText("Stop");
        } else if (isConnected) {
            viewStatusDot.setBackgroundResource(R.drawable.shape_status_dot_connected);
            tvStatusText.setText("Connected");
            progressIndicator.setVisibility(View.GONE);
            btnRetry.setVisibility(View.GONE);
            cardConnection.setVisibility(View.VISIBLE);
            btnToggleTunnel.setText("Stop");

            String mcpUrl = TunnelManager.getInstance().getPublicMcpUrl();
            if (mcpUrl.isEmpty()) {
                mcpUrl = publicBaseUrl + "/mcp";
            }
            tvMcpUrl.setText(mcpUrl);
            updateHeaderValueDisplay();
        } else if (isError) {
            viewStatusDot.setBackgroundResource(R.drawable.shape_status_dot_error);
            tvStatusText.setText(statusText);
            progressIndicator.setVisibility(View.GONE);
            btnRetry.setVisibility(View.VISIBLE);
            cardConnection.setVisibility(View.GONE);
            btnToggleTunnel.setText("Start");
        } else {
            viewStatusDot.setBackgroundResource(R.drawable.shape_status_dot_stopped);
            tvStatusText.setText("Stopped");
            progressIndicator.setVisibility(View.GONE);
            btnRetry.setVisibility(View.GONE);
            cardConnection.setVisibility(View.GONE);
            btnToggleTunnel.setText("Start");
        }
    }

    @Override
    public void onTunnelStateChanged(boolean running, String statusText, String publicBaseUrl) {
        runOnUiThread(() -> updateTunnelStatusUi(running, statusText, publicBaseUrl));
    }
}
