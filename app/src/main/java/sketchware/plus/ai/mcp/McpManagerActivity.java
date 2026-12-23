package sketchware.plus.ai.mcp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.method.PasswordTransformationMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sketchware.plus.R;
import sketchware.plus.databinding.ActivityMcpManagerBinding;
import sketchware.plus.utility.SketchwareUtil;

public class McpManagerActivity extends BaseAppCompatActivity
        implements McpLog.Listener, McpServer.StatusListener, TunnelManager.Listener {

    private static final String PREFS_NAME = "sketchware_mcp_prefs";
    private static final String KEY_API_KEY = "mcp_api_key";
    private static final String KEY_PORT = "mcp_port";

    private ActivityMcpManagerBinding binding;
    private String scId;
    private ActionLogAdapter adapter;
    private SharedPreferences prefs;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);
        binding = ActivityMcpManagerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        scId = getIntent().getStringExtra("sc_id");
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.mcp_manager_title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        adapter = new ActionLogAdapter(this::confirmAndUndo);
        binding.actionLogRecycler.setLayoutManager(new LinearLayoutManager(this));
        binding.actionLogRecycler.setAdapter(adapter);

        currentApiKeyText(); // Ensures key is initialized in prefs

        McpServer server = McpServer.getInstance();
        server.init(this);
        if (!isServerRunning()) {
            TunnelManager.getInstance().prewarm(this);
        }

        binding.btnToggleServer.setOnClickListener(v -> toggleServer());
        binding.btnTokenSettings.setOnClickListener(v -> startActivity(new Intent(this, sketchware.plus.activities.settings.TunnelSettingsActivity.class)));
        binding.btnNewUrl.setOnClickListener(v -> {
            String provider = TunnelManager.getInstance().getProvider(this);
            if ("ngrok".equalsIgnoreCase(provider)) {
                return;
            }
            if (isServerRunning()) {
                SketchwareUtil.toast("Stop bridge first to generate new tunnel URL");
                return;
            }
            TunnelManager.clearSavedCredentials(this);
            TunnelManager.getInstance().prewarm(this);
            SketchwareUtil.toast("Generating fresh endpoint in background. Tap Start to connect.");
        });
        binding.btnCopyUrl.setOnClickListener(v -> {
            String pub = TunnelManager.getInstance().getPublicMcpUrl();
            String url = !pub.isEmpty() ? pub : server.getEndpointUrl();
            copyText("Bridge Endpoint URL", url);
        });
        binding.btnCopyKey.setOnClickListener(v -> copyText("Access Token", currentApiKeyText()));
        binding.btnCopyConfig.setOnClickListener(v -> {
            String pub = TunnelManager.getInstance().getPublicMcpUrl();
            String url = !pub.isEmpty() ? pub : server.getEndpointUrl();
            String key = currentApiKeyText();
            String json = "{\n  \"mcpServers\": {\n    \"sketchware-plus\": {\n      \"url\": \""
                    + url + "\",\n      \"headers\": {\n        \"X-API-Key\": \""
                    + key + "\"\n      }\n    }\n  }\n}";
            copyText("MCP JSON Config", json);
        });
        binding.btnGeminiSetup.setOnClickListener(v -> showGeminiSetupDialog());
        binding.btnClearLog.setOnClickListener(v -> {
            if (scId != null && !scId.trim().isEmpty()) {
                ioExecutor.execute(() -> McpLog.clear(scId));
            }
        });

        McpLog.addListener(this);
        server.addStatusListener(this);
        TunnelManager.getInstance().addListener(this);

        updateServerUi();

        boolean isProjectContext = scId != null && !scId.trim().isEmpty() && !"system".equalsIgnoreCase(scId);
        binding.actionHistoryCard.setVisibility(isProjectContext ? View.VISIBLE : View.GONE);
        if (isProjectContext) {
            reloadLog();
        }
    }

    private void showGeminiSetupDialog() {
        String pub = TunnelManager.getInstance().getPublicMcpUrl();
        String url = !pub.isEmpty() ? pub : McpServer.getInstance().getEndpointUrl();
        String clientId = McpOAuthManager.STATIC_CLIENT_ID;
        String key = currentApiKeyText();
        boolean isPublic = !pub.isEmpty();
        String cliCommand = "gemini mcp add --transport http --header \"X-API-Key: " + key + "\" sketchware-plus " + url;

        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View sheetView = getLayoutInflater().inflate(R.layout.dialog_mcp_gemini_setup, null);
        sheet.setContentView(sheetView);

        View offlineBanner = sheetView.findViewById(R.id.gemini_offline_banner);
        TextView urlText = sheetView.findViewById(R.id.gemini_url_text);
        TextView clientIdText = sheetView.findViewById(R.id.gemini_client_id_text);
        TextView tokenText = sheetView.findViewById(R.id.gemini_token_text);
        TextView cliText = sheetView.findViewById(R.id.gemini_cli_text);

        MaterialButton btnToggleTokenVisibility = sheetView.findViewById(R.id.btn_toggle_gemini_token_visibility);
        MaterialButton btnCopyUrl = sheetView.findViewById(R.id.btn_copy_gemini_url);
        MaterialButton btnCopyClientId = sheetView.findViewById(R.id.btn_copy_gemini_client_id);
        MaterialButton btnCopyToken = sheetView.findViewById(R.id.btn_copy_gemini_token);
        MaterialButton btnCopyCli = sheetView.findViewById(R.id.btn_copy_gemini_cli);
        MaterialButton btnClose = sheetView.findViewById(R.id.btn_gemini_close);
        MaterialButton btnDone = sheetView.findViewById(R.id.btn_gemini_done);

        offlineBanner.setVisibility(isPublic ? View.GONE : View.VISIBLE);
        urlText.setText(url);
        clientIdText.setText(clientId);

        final boolean[] isTokenRevealed = new boolean[]{false};
        Runnable updateGeminiTokenDisplay = () -> {
            if (isTokenRevealed[0]) {
                tokenText.setText(key);
                cliText.setText(cliCommand);
                if (btnToggleTokenVisibility != null) {
                    btnToggleTokenVisibility.setIconResource(R.drawable.ic_visibility_off);
                }
                if (sheet.getWindow() != null) {
                    sheet.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
            } else {
                tokenText.setText("••••••••••••••••");
                cliText.setText("gemini mcp add --transport http --header \"X-API-Key: ••••••••••••\" sketchware-plus " + url);
                if (btnToggleTokenVisibility != null) {
                    btnToggleTokenVisibility.setIconResource(R.drawable.ic_visibility);
                }
                if (sheet.getWindow() != null) {
                    sheet.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
            }
        };

        if (btnToggleTokenVisibility != null) {
            btnToggleTokenVisibility.setOnClickListener(v -> {
                isTokenRevealed[0] = !isTokenRevealed[0];
                updateGeminiTokenDisplay.run();
            });
        }

        updateGeminiTokenDisplay.run();

        btnCopyUrl.setOnClickListener(v -> copyWithFeedback(btnCopyUrl, "Copy", "Gemini MCP URL", url));
        btnCopyClientId.setOnClickListener(v -> copyWithFeedback(btnCopyClientId, "Copy ID", "OAuth Client ID", clientId));
        btnCopyToken.setOnClickListener(v -> copyWithFeedback(btnCopyToken, "Copy", "Access Token", key));
        btnCopyCli.setOnClickListener(v -> copyWithFeedback(btnCopyCli, "Copy", "Gemini CLI Command", cliCommand));
        btnClose.setOnClickListener(v -> sheet.dismiss());
        btnDone.setOnClickListener(v -> sheet.dismiss());

        sheet.setOnShowListener(d -> {
            updateGeminiTokenDisplay.run();
            View bottomSheet = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                com.google.android.material.bottomsheet.BottomSheetBehavior<View> behavior =
                        com.google.android.material.bottomsheet.BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        sheet.show();
    }

    private void copyWithFeedback(MaterialButton button, String defaultLabel, String clipLabel, String text) {
        copyText(clipLabel, text);
        button.setText("Copied");
        button.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                button.setText(defaultLabel);
            }
        }, 1500);
    }

    private void showAccessTokenDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_mcp_token_settings, null);
        com.google.android.material.textfield.TextInputLayout tilTokenInput = dialogView.findViewById(R.id.til_token_input);
        com.google.android.material.textfield.TextInputEditText tokenInput = dialogView.findViewById(R.id.token_input);
        MaterialButton btnRegen = dialogView.findViewById(R.id.btn_regen_token);

        String currentKey = currentApiKeyText();
        tokenInput.setText(currentKey);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Access Token Settings")
                .setView(dialogView)
                .setPositiveButton("Save", (d, w) -> {
                    String val = tokenInput.getText() != null ? tokenInput.getText().toString().trim() : "";
                    if (!val.isEmpty()) {
                        TunnelManager.getInstance().saveBearerKey(this, val);
                        McpServer.getInstance().onApiKeyChanged(val);
                        SketchwareUtil.toast("Access Token saved");
                    }
                })
                .setNegativeButton(R.string.common_word_cancel, null)
                .create();

        Runnable updateDialogSecureFlag = () -> {
            if (dialog.getWindow() != null) {
                boolean isRevealed = !(tokenInput.getTransformationMethod() instanceof PasswordTransformationMethod);
                if (isRevealed) {
                    dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                } else {
                    dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
            }
        };

        if (tilTokenInput != null) {
            tilTokenInput.setEndIconOnClickListener(v -> {
                int selection = tokenInput.getSelectionEnd();
                if (tokenInput.getTransformationMethod() instanceof PasswordTransformationMethod) {
                    tokenInput.setTransformationMethod(null);
                } else {
                    tokenInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
                }
                if (selection >= 0) {
                    tokenInput.setSelection(selection);
                }
                updateDialogSecureFlag.run();
            });
        }

        btnRegen.setOnClickListener(v -> {
            if (isServerRunning()) {
                SketchwareUtil.toast("Stop bridge first to change access token");
                return;
            }
            String fresh = TunnelManager.getInstance().generateNewBearerKey(this);
            tokenInput.setText(fresh);
            McpServer.getInstance().onApiKeyChanged(fresh);
            SketchwareUtil.toast("New Access Token generated");
            updateDialogSecureFlag.run();
        });

        dialog.setOnShowListener(d -> updateDialogSecureFlag.run());
        dialog.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateServerUi();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        McpLog.removeListener(this);
        McpServer.getInstance().removeStatusListener(this);
        TunnelManager.getInstance().removeListener(this);
        ioExecutor.shutdown();
    }

    private String currentApiKeyText() {
        return TunnelManager.getInstance().getOrCreateBearerKeyDecrypted(this);
    }

    private boolean isServerRunning() {
        return McpServer.getInstance().isRunning() || TunnelManager.getInstance().isRunning();
    }

    private void startServerService(int port) {
        String key = currentApiKeyText();
        prefs.edit().putInt(KEY_PORT, port).putString(KEY_API_KEY, key).apply();
        Intent startIntent = new Intent(this, McpService.class);
        startIntent.setAction(McpService.ACTION_START);
        startIntent.putExtra(McpService.EXTRA_SC_ID, scId);
        startIntent.putExtra(McpService.EXTRA_PORT, port);
        startIntent.putExtra(McpService.EXTRA_API_KEY, key);
        ContextCompat.startForegroundService(this, startIntent);
    }

    private void checkAndRequestBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Unrestricted Battery Recommended")
                        .setMessage("To ensure the AI Remote Bridge stays connected in the background when your phone screen turns off, please allow Sketchware Plus to ignore battery optimizations.")
                        .setPositiveButton("Allow Unrestricted", (d, w) -> {
                            try {
                                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                                intent.setData(Uri.parse("package:" + getPackageName()));
                                startActivity(intent);
                            } catch (Exception e) {
                                try {
                                    Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                                    startActivity(intent);
                                } catch (Exception ignored) {}
                            }
                        })
                        .setNegativeButton("Later", null)
                        .show();
            }
        }
    }

    private void toggleServer() {
        if (isServerRunning()) {
            TunnelManager.getInstance().stop();
            Intent stopIntent = new Intent(this, McpService.class);
            stopIntent.setAction(McpService.ACTION_STOP);
            startService(stopIntent);
            return;
        }
        String provider = TunnelManager.getInstance().getProvider(this);
        if ("ngrok".equalsIgnoreCase(provider)) {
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
        checkAndRequestBatteryOptimization();
        startServerService(McpServer.DEFAULT_PORT);
        SketchwareUtil.toast("Starting AI Remote Bridge...");
    }

    private void confirmAndUndo(McpLog.Entry entry) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Undo Action?")
                .setMessage("Revert \"" + entry.tool + "\" (" + entry.summary + ") and restore previous files?")
                .setPositiveButton("Undo", (d, w) -> ioExecutor.execute(() -> {
                    String err = McpLog.undo(scId, entry.id);
                    runOnUiThread(() -> {
                        if (err == null) {
                            SketchwareUtil.toast("Action undone & files restored");
                        } else {
                            SketchwareUtil.toastError(err);
                        }
                    });
                }))
                .setNegativeButton(R.string.common_word_cancel, null)
                .show();
    }

    private void updateServerUi() {
        boolean tunnelRunning = TunnelManager.getInstance().isRunning();
        String pub = TunnelManager.getInstance().getPublicMcpUrl();
        String status = TunnelManager.getInstance().getStatusText();

        boolean isOnline = !pub.isEmpty();
        boolean isConnecting = tunnelRunning && pub.isEmpty();
        boolean activeState = isOnline || isConnecting;
        boolean isFailed = !activeState && status != null && (status.contains("failed") || status.contains("error") || status.contains("missing") || status.contains("timeout"));

        if (isOnline) {
            binding.serverStatusText.setText("ONLINE • " + pub);
            if (TunnelManager.getInstance().consumeDomainRenewedFlag()) {
                showDomainRenewedDialog(pub);
            }
        } else if (isConnecting) {
            binding.serverStatusText.setText("CONNECTING • " + (status != null && !status.isEmpty() ? status : "Establishing Secure Tunnel..."));
        } else if (isFailed) {
            binding.serverStatusText.setText(status);
        } else {
            binding.serverStatusText.setText("OFFLINE • Bridge Disconnected");
        }

        binding.btnToggleServer.setText(activeState ? R.string.mcp_manager_stop : R.string.mcp_manager_start);

        String provider = TunnelManager.getInstance().getProvider(this);
        boolean isNgrok = "ngrok".equalsIgnoreCase(provider);
        binding.btnNewUrl.setVisibility(isNgrok ? View.GONE : View.VISIBLE);
    }

    private void showDomainRenewedDialog(String newUrl) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("New Endpoint URL Generated")
                .setMessage("Your previous AI Bridge domain expired after a long period of inactivity. A new endpoint URL has been generated:\n\n"
                        + newUrl + "\n\nPlease update the URL/configuration in Gemini, Claude, Cursor, or Windsurf.")
                .setPositiveButton("Copy URL", (d, w) -> copyText("Bridge Endpoint URL", newUrl))
                .setNeutralButton("Copy JSON Config", (d, w) -> {
                    String key = currentApiKeyText();
                    String json = "{\n  \"mcpServers\": {\n    \"sketchware-plus\": {\n      \"url\": \""
                            + newUrl + "\",\n      \"headers\": {\n        \"X-API-Key\": \""
                            + key + "\"\n      }\n    }\n  }\n}";
                    copyText("MCP JSON Config", json);
                })
                .setNegativeButton("OK", null)
                .show();
    }

    private void reloadLog() {
        ioExecutor.execute(() -> {
            List<McpLog.Entry> entries = McpLog.getEntries(scId);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                adapter.submit(entries);
                binding.emptyLogText.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            SketchwareUtil.toast(label + " copied");
        }
    }

    @Override
    public void onLogUpdated(String updatedScId) {
        if (scId != null && scId.equals(updatedScId)) {
            reloadLog();
        }
    }

    @Override
    public void onStatusChanged(boolean running, int port, String activeScId, String error) {
        runOnUiThread(this::updateServerUi);
    }

    @Override
    public void onTunnelStateChanged(boolean running, String statusText, String publicBaseUrl) {
        runOnUiThread(this::updateServerUi);
    }

    private interface UndoClickListener {
        void onUndoClick(McpLog.Entry entry);
    }

    private static final class ActionLogAdapter extends RecyclerView.Adapter<ActionLogAdapter.VH> {
        private final List<McpLog.Entry> items = new ArrayList<>();
        private final UndoClickListener undoListener;

        ActionLogAdapter(UndoClickListener undoListener) {
            this.undoListener = undoListener;
        }

        void submit(List<McpLog.Entry> newItems) {
            items.clear();
            items.addAll(newItems);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_mcp_action_log, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            McpLog.Entry e = items.get(position);
            String badge = e.undone ? "UNDONE" : (e.success ? "OK" : "ERROR");
            h.title.setText(e.tool + "  •  " + badge);
            h.subtitle.setText("[" + e.timestamp + "] " + e.summary + (e.error != null ? "\n" + e.error : ""));
            h.btnUndo.setVisibility(e.canUndo() ? View.VISIBLE : View.GONE);
            h.btnUndo.setOnClickListener(v -> undoListener.onUndoClick(e));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView subtitle;
            final MaterialButton btnUndo;

            VH(View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.log_title);
                subtitle = itemView.findViewById(R.id.log_subtitle);
                btnUndo = itemView.findViewById(R.id.btn_undo_action);
            }
        }
    }
}