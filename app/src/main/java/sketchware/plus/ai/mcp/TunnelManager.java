package sketchware.plus.ai.mcp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.system.Os;
import android.util.Base64;
import android.util.Log;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import sketchware.plus.utility.TunnelKeyStoreHelper;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * High-speed inbuilt Cloudflare Quick Tunnel and ngrok Tunnel for Android MCP:
 *  1) Supports dynamic provider selection (Cloudflare vs ngrok native engine),
 *  2) Ensures ngrok v3 agent (>= 3.31.0) is downloaded and verified, avoiding legacy v2 (2.3.41).
 *  3) Background pre-warming and fast connection startup.
 */
public final class TunnelManager {

    public interface Listener {
        void onTunnelStateChanged(boolean running, String statusText, String publicBaseUrl);
    }

    public static final String AUTOSTART_OFF = "off";
    public static final String AUTOSTART_APP = "app_open";
    public static final String AUTOSTART_PROJECT = "project_open";

    private static final String TAG_CLOUDFLARE = "Sketchware-Cloudflare";
    private static final String TAG_NGROK = "Sketchware-Ngrok";

    private static final String PREFS_TUNNEL = "sketchware_tunnel_creds";
    private static final String KEY_PROVIDER = "tunnel_provider";
    private static final String KEY_NGROK_TOKEN_ENC = "ngrok_token_enc";
    private static final String KEY_NGROK_DOMAIN = "ngrok_domain";
    private static final String KEY_NGROK_AUTO_START = "ngrok_auto_start_mode";
    private static final String KEY_BEARER_KEY_ENC = "bearer_key_enc";

    private static final String KEY_TUNNEL_ID = "cf_tunnel_id";
    private static final String KEY_HOSTNAME = "cf_hostname";
    private static final String KEY_ACCOUNT_TAG = "cf_account_tag";
    private static final String KEY_SECRET = "cf_secret";
    private static final String KEY_CREATED_AT = "cf_created_at";
    private static final String KEY_LAST_CONNECTED_AT = "cf_last_connected_at";
    private static final String KEY_CACHED_EDGES = "cf_cached_edges";
    private final AtomicInteger session = new AtomicInteger();
    private final Object ngrokLock = new Object();
    private volatile Process ngrokProcess;


    private static final long STALE_REUSE_MAX_AGE_MS = 15L * 60L * 1000L;
    private static final long PREWARM_FRESH_MAX_AGE_MS = 10L * 60L * 1000L;
    private static final long REUSE_CONNECT_TIMEOUT_MS = 4_500L;
    private static final long FRESH_CONNECT_TIMEOUT_MS = 12_000L;
    private boolean stale(int s) {
        return !running || s != session.get();
    }

    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");
    private static final List<String> FALLBACK_EDGES = Collections.unmodifiableList(Arrays.asList(
            "198.41.192.167:7844",
            "198.41.200.113:7844"
    ));

    private static final OkHttpClient API_HTTP = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build();

    private static final OkHttpClient DOWNLOAD_HTTP = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build();

    private static final TunnelManager INSTANCE = new TunnelManager();

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService parallelPool = Executors.newCachedThreadPool();
    private final Object binaryLock = new Object();
    private final Object prewarmCredLock = new Object();

    private volatile Process process;
    private volatile boolean running;
    private volatile boolean domainRenewed;
    private volatile String activeProvider;
    private volatile String statusText = "OFFLINE";
    private volatile String publicBaseUrl = "";
    private volatile List<String> cachedEdgesMem = null;
    private volatile Future<File> inFlightBinaryFuture = null;
    private volatile Future<JsonObject> inFlightCredsFuture = null;

    private TunnelManager() {
    }

    public static TunnelManager getInstance() {
        return INSTANCE;
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public boolean isRunning() {
        return running;
    }

    public String getStatusText() {
        return statusText;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public String getPublicMcpUrl() {
        return (publicBaseUrl != null && !publicBaseUrl.isEmpty()) ? publicBaseUrl + "/mcp" : "";
    }

    public boolean consumeDomainRenewedFlag() {
        if (domainRenewed) {
            domainRenewed = false;
            return true;
        }
        return false;
    }

    public boolean isDomainRenewed() {
        return domainRenewed;
    }

    public String getProvider(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        return sp.getString(KEY_PROVIDER, "ngrok");
    }

    public void saveSettings(Context ctx, String provider, String ngrokToken, String ngrokDomain) {
        saveSettings(ctx, provider, ngrokToken, ngrokDomain, getNgrokAutoStartMode(ctx));
    }

    public void saveSettings(Context ctx, String provider, String ngrokToken, String ngrokDomain, String autoStartMode) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String encToken = TunnelKeyStoreHelper.encrypt(ngrokToken);
        sp.edit()
                .putString(KEY_PROVIDER, provider != null ? provider : "cloudflare")
                .putString(KEY_NGROK_TOKEN_ENC, encToken)
                .putString(KEY_NGROK_DOMAIN, cleanDomain(ngrokDomain))
                .putString(KEY_NGROK_AUTO_START, autoStartMode != null ? autoStartMode : AUTOSTART_OFF)
                .apply();
    }

    public String getNgrokAutoStartMode(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        return sp.getString(KEY_NGROK_AUTO_START, AUTOSTART_OFF);
    }

    public boolean shouldAutoStartNgrok(Context ctx, String trigger) {
        if (ctx == null) return false;
        String provider = getProvider(ctx);
        if (!"ngrok".equalsIgnoreCase(provider)) {
            return false;
        }

        String autoStartMode = getNgrokAutoStartMode(ctx);
        if (AUTOSTART_OFF.equalsIgnoreCase(autoStartMode)) {
            return false;
        }

        if (!trigger.equalsIgnoreCase(autoStartMode)) {
            return false;
        }

        if (isRunning() || "Starting...".equals(getStatusText()) || getStatusText().startsWith("Connecting")) {
            return false;
        }

        String abis = java.util.Arrays.toString(android.os.Build.SUPPORTED_ABIS);
        boolean is64Bit = abis.contains("arm64-v8a") || abis.contains("x86_64");
        if (!is64Bit) {
            return false;
        }

        String token = getNgrokTokenDecrypted(ctx);
        String domain = getNgrokDomain(ctx);
        return token != null && !token.trim().isEmpty() && domain != null && !domain.trim().isEmpty();
    }

    public String getNgrokTokenDecrypted(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String enc = sp.getString(KEY_NGROK_TOKEN_ENC, "");
        return TunnelKeyStoreHelper.decrypt(enc);
    }

    public String getNgrokDomain(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        return sp.getString(KEY_NGROK_DOMAIN, "");
    }

    public static String cleanDomain(String domain) {
        if (domain == null) return "";
        String clean = domain.trim();
        if (clean.startsWith("https://")) {
            clean = clean.substring(8);
        } else if (clean.startsWith("http://")) {
            clean = clean.substring(7);
        }
        if (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean.trim();
    }

    public String getBearerKeyDecrypted(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String enc = sp.getString(KEY_BEARER_KEY_ENC, "");
        String decrypted = TunnelKeyStoreHelper.decrypt(enc);
        if (decrypted == null || decrypted.isEmpty()) {
            return generateNewBearerKey(ctx);
        }
        return decrypted;
    }

    public String getOrCreateBearerKeyDecrypted(Context ctx) {
        return getBearerKeyDecrypted(ctx);
    }

    public void saveBearerKey(Context ctx, String newKey) {
        if (newKey == null || newKey.trim().isEmpty()) return;
        String enc = TunnelKeyStoreHelper.encrypt(newKey.trim());
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_BEARER_KEY_ENC, enc).apply();
    }

    public String generateNewBearerKey(Context ctx) {
        byte[] randomBytes = new byte[12];
        new SecureRandom().nextBytes(randomBytes);
        StringBuilder sb = new StringBuilder("swp_");
        for (byte b : randomBytes) {
            sb.append(String.format(Locale.US, "%02x", b));
        }
        String newKey = sb.toString();
        saveBearerKey(ctx, newKey);
        return newKey;
    }

    public static void clearSavedCredentials(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        sp.edit()
                .remove(KEY_TUNNEL_ID)
                .remove(KEY_HOSTNAME)
                .remove(KEY_ACCOUNT_TAG)
                .remove(KEY_SECRET)
                .remove(KEY_CREATED_AT)
                .remove(KEY_LAST_CONNECTED_AT)
                .apply();
        synchronized (INSTANCE.prewarmCredLock) {
            Future<JsonObject> f = INSTANCE.inFlightCredsFuture;
            if (f != null && !f.isDone()) {
                f.cancel(true);
            }
            INSTANCE.inFlightCredsFuture = null;
        }
    }

    public void prewarm(Context context) {
        if (context == null || running) return;
        final Context appCtx = context.getApplicationContext();
        String provider = getProvider(appCtx);
        if ("ngrok".equalsIgnoreCase(provider)) {
            parallelPool.execute(() -> {
                try {
                    ensureNgrokBinaryInternal(appCtx, false);
                } catch (Exception ignored) {
                }
            });
            return;
        }

        parallelPool.execute(() -> refreshEdgeIpsInBackground(appCtx));
        File existingBin = new File(appCtx.getFilesDir(), "cloudflared");
        if (!existingBin.exists() || existingBin.length() <= 1_000_000L) {
            getOrStartBinaryFuture(appCtx, false);
        }
        if (!hasFreshSavedCredentials(appCtx, STALE_REUSE_MAX_AGE_MS)) {
            getOrStartFreshCredsFuture(appCtx);
        }
    }

    private Future<File> getOrStartBinaryFuture(Context appCtx, boolean emitProgress) {
        synchronized (binaryLock) {
            if (inFlightBinaryFuture != null && !inFlightBinaryFuture.isCancelled()) {
                if (!inFlightBinaryFuture.isDone()) {
                    return inFlightBinaryFuture;
                }
                try {
                    File f = inFlightBinaryFuture.get();
                    if (f != null && f.exists() && f.length() > 1_000_000L) {
                        return inFlightBinaryFuture;
                    }
                } catch (Exception ignored) {
                }
            }
            inFlightBinaryFuture = parallelPool.submit(() -> ensureBinaryInternal(appCtx, emitProgress));
            return inFlightBinaryFuture;
        }
    }

    private Future<JsonObject> getOrStartFreshCredsFuture(Context appCtx) {
        synchronized (prewarmCredLock) {
            if (inFlightCredsFuture != null && !inFlightCredsFuture.isCancelled()) {
                if (!inFlightCredsFuture.isDone()) {
                    return inFlightCredsFuture;
                }
                try {
                    JsonObject existing = inFlightCredsFuture.get();
                    if (existing != null && hasFreshSavedCredentials(appCtx, PREWARM_FRESH_MAX_AGE_MS)) {
                        return inFlightCredsFuture;
                    }
                } catch (Exception ignored) {
                }
            }
            inFlightCredsFuture = parallelPool.submit(() -> fetchAndSaveFreshCredentials(appCtx));
            return inFlightCredsFuture;
        }
    }

    private void emit(boolean isRunning, String status, String baseUrl) {
        this.running = isRunning;
        this.statusText = status;
        this.publicBaseUrl = baseUrl != null ? baseUrl : "";
        for (Listener l : listeners) {
            try {
                l.onTunnelStateChanged(this.running, this.statusText, this.publicBaseUrl);
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean hasFreshSavedCredentials(Context ctx, long maxAgeMs) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String savedId = sp.getString(KEY_TUNNEL_ID, null);
        String savedHost = sp.getString(KEY_HOSTNAME, null);
        String savedAccount = sp.getString(KEY_ACCOUNT_TAG, null);
        String savedSecret = sp.getString(KEY_SECRET, null);
        if (savedId == null || savedHost == null || savedAccount == null || savedSecret == null) {
            return false;
        }
        long lastActive = Math.max(sp.getLong(KEY_LAST_CONNECTED_AT, 0L), sp.getLong(KEY_CREATED_AT, 0L));
        if (lastActive <= 0L) return false;
        return (System.currentTimeMillis() - lastActive) <= maxAgeMs;
    }

    private static JsonObject readSavedCredentials(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String savedId = sp.getString(KEY_TUNNEL_ID, null);
        String savedHost = sp.getString(KEY_HOSTNAME, null);
        String savedAccount = sp.getString(KEY_ACCOUNT_TAG, null);
        String savedSecret = sp.getString(KEY_SECRET, null);
        if (savedId == null || savedHost == null || savedAccount == null || savedSecret == null) {
            return null;
        }
        JsonObject res = new JsonObject();
        res.addProperty("id", savedId);
        res.addProperty("hostname", savedHost);
        res.addProperty("account_tag", savedAccount);
        res.addProperty("secret", savedSecret);
        return res;
    }

    private static void markCredentialsConnected(Context ctx) {
        ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_CONNECTED_AT, System.currentTimeMillis())
                .apply();
    }

    private static JsonObject fetchAndSaveFreshCredentials(Context ctx) throws IOException {
        JsonObject result = requestQuickTunnelFromApi();
        try {
            String id = result.get("id").getAsString();
            String host = result.get("hostname").getAsString();
            String account = result.get("account_tag").getAsString();
            String secret = result.get("secret").getAsString();
            long now = System.currentTimeMillis();
            ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_TUNNEL_ID, id)
                    .putString(KEY_HOSTNAME, host)
                    .putString(KEY_ACCOUNT_TAG, account)
                    .putString(KEY_SECRET, secret)
                    .putLong(KEY_CREATED_AT, now)
                    .apply();
        } catch (Exception ignored) {
        }
        return result;
    }

    private JsonObject getOrRequestTunnelCredentials(Context ctx, boolean forceNew) throws Exception {
        if (!forceNew && hasFreshSavedCredentials(ctx, STALE_REUSE_MAX_AGE_MS)) {
            JsonObject saved = readSavedCredentials(ctx);
            if (saved != null) return saved;
        }
        if (forceNew) {
            synchronized (prewarmCredLock) {
                inFlightCredsFuture = null;
            }
            return fetchAndSaveFreshCredentials(ctx);
        }
        Future<JsonObject> future = getOrStartFreshCredsFuture(ctx);
        JsonObject res = future.get(12, TimeUnit.SECONDS);
        if (res != null) return res;
        return fetchAndSaveFreshCredentials(ctx);
    }

    public void start(Context context, int localPort) {
        final Context appCtx = context.getApplicationContext();
        String selectedProvider = getProvider(appCtx);

        if (running) {
            if (selectedProvider != null && selectedProvider.equalsIgnoreCase(this.activeProvider)) {
                return;
            }
            stop();
        }

        this.activeProvider = selectedProvider;
        if ("ngrok".equalsIgnoreCase(selectedProvider)) {
            startNgrok(appCtx, localPort);
        } else {
            startCloudflare(appCtx, localPort);
        }
    }

    private void startNgrok(Context appCtx, int localPort) {
        String abis = Arrays.toString(Build.SUPPORTED_ABIS);
        if (!abis.contains("arm64-v8a") && !abis.contains("x86_64")) {
            emit(false, "ngrok requires a 64-bit device", "");
            return;
        }
        final int s = session.incrementAndGet();
        emit(true, "Connecting ngrok tunnel...", "");

        executor.execute(() -> {
            if (stale(s)) return;
            try {
                String token = getNgrokTokenDecrypted(appCtx);
                String domain = cleanDomain(getNgrokDomain(appCtx));
                if (token == null || token.trim().isEmpty()) {
                    emit(false, "Bridge failed: Missing ngrok authtoken", "");
                    return;
                }
                if (domain.isEmpty()) {
                    emit(false, "Bridge failed: Missing ngrok domain", "");
                    return;
                }
                killCurrentProcessOnly();
                startNgrokNativeProcess(appCtx, localPort, token.trim(), domain, s);
            } catch (Throwable t) {
                Log.e(TAG_NGROK, "Fatal error in startNgrok", t);
                if (stale(s)) return;
                killCurrentProcessOnly();
                emit(false, "Bridge error: " + truncate(String.valueOf(t.getMessage()), 120), "");
            }
        });
    }


    private void startNgrokNativeProcess(Context appCtx, int localPort, String token,
                                         String domain, int s) throws Exception {
        File bin;
        synchronized (ngrokLock) {
            bin = ensureNgrokBinaryInternal(appCtx, true);
        }
        if (stale(s)) return;

        // DNS fix: ngrok can't find Android's DNS by itself
        File cfg = new File(appCtx.getFilesDir(), "ngrok.yml");
        try (java.io.FileWriter w = new java.io.FileWriter(cfg)) {
            w.write("version: \"3\"\n"
                    + "agent:\n"
                    + "  dns_resolver_ips:\n"
                    + "    - 8.8.8.8\n"
                    + "    - 1.1.1.1\n"
                    + "  crl_noverify: true\n"
                    + "  update_check: false\n");
        }

        ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(), "http",
                "--config", cfg.getAbsolutePath(),
                "--url", "https://" + domain,
                "--log", "stdout", String.valueOf(localPort));
        pb.redirectErrorStream(true);
        pb.environment().put("NGROK_AUTHTOKEN", token);
        pb.environment().put("HOME", appCtx.getFilesDir().getAbsolutePath());
        pb.environment().put("TMPDIR", appCtx.getCacheDir().getAbsolutePath());
        pb.environment().put("USER", "sketchware");
        pb.environment().put("SSL_CERT_DIR", "/system/etc/security/cacerts");
        String ca = ensureCaCertBundle(appCtx);
        if (ca != null) pb.environment().put("SSL_CERT_FILE", ca);

        Process proc = pb.start();
        this.process = proc;
        if (stale(s)) {
            proc.destroy();
            return;
        }

        final AtomicBoolean online = new AtomicBoolean(false);
        final AtomicBoolean killing = new AtomicBoolean(false);
        final AtomicReference<String> lastError = new AtomicReference<>("");
        final AtomicReference<String> lastOutputLine = new AtomicReference<>("");
        final CountDownLatch latch = new CountDownLatch(1);
        final String url = "https://" + domain;

        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String lower = line.toLowerCase(Locale.US);
                    Log.e(TAG_NGROK, "[out] " + line);
                    if (lower.contains("netlinkrib")) continue; // harmless on Android

                    if (!line.trim().isEmpty()) lastOutputLine.set(line.trim());

                    // success check MUST come first
                    if (lower.contains("started tunnel")) {
                        if (!stale(s) && online.compareAndSet(false, true)) {
                            emit(true, "ONLINE • " + url + "/mcp", url);
                            latch.countDown();
                        }
                    } else if (lower.contains("lvl=eror") || lower.contains("lvl=crit")
                            || lower.contains("lvl=warn") || lower.contains("err_ngrok")
                            || lower.contains("err=") || lower.contains("error")
                            || lower.contains("failed") || lower.contains("invalid")
                            || lower.contains("unauthorized") || lower.contains("denied")
                            || lower.contains("unknown flag")) {
                        String extracted = extractNgrokError(line);
                        if (extracted != null && !extracted.isEmpty()) lastError.set(extracted);
                    }
                }
            } catch (IOException e) {
                if (!stale(s) && !killing.get()) {
                    Log.e(TAG_NGROK, "Error reading ngrok output", e);
                }
            } finally {
                latch.countDown();
            }
        }, "Sketchware-Ngrok-Reader");
        reader.setDaemon(true);
        reader.start();

        latch.await(15, TimeUnit.SECONDS);
        if (!online.get()) {
            killing.set(true);
            proc.destroyForcibly();
        }
        proc.waitFor();
        reader.join(500);

        if (stale(s)) return;
        this.process = null;
        String err = lastError.get();
        if (err.isEmpty() && !lastOutputLine.get().isEmpty()) {
            err = extractNgrokError(lastOutputLine.get());
        }
        if (err == null || err.isEmpty()) {
            err = "ngrok process stopped or timed out (Verify authtoken & domain)";
        }
        emit(false, "Bridge failed: " + err, "");
    }
    private void startCloudflare(Context appCtx, int localPort) {
        emit(true, "Connecting AI Remote Bridge...", "");

        executor.execute(() -> {
            try {
                boolean hadSavedCreds = readSavedCredentials(appCtx) != null;
                boolean canReuseSaved = hasFreshSavedCredentials(appCtx, STALE_REUSE_MAX_AGE_MS);
                if (hadSavedCreds && !canReuseSaved) {
                    domainRenewed = true;
                }

                Future<File> binFuture = getOrStartBinaryFuture(appCtx, true);
                Future<List<String>> edgesFuture = parallelPool.submit(() -> resolveCloudflareEdgesFast(appCtx));
                Future<JsonObject> initialCredsFuture = parallelPool.submit(() -> getOrRequestTunnelCredentials(appCtx, !canReuseSaved));

                File bin = binFuture.get();
                if (!running) return;
                List<String> edgeAddrs = edgesFuture.get(3, TimeUnit.SECONDS);
                if (edgeAddrs == null || edgeAddrs.isEmpty()) edgeAddrs = FALLBACK_EDGES;

                boolean forceNew = !canReuseSaved;
                for (int attempt = 0; attempt < 2; attempt++) {
                    if (!running) break;

                    JsonObject tunnelResult;
                    if (attempt == 0) {
                        tunnelResult = initialCredsFuture.get(12, TimeUnit.SECONDS);
                    } else {
                        emit(true, "Generating fresh endpoint...", "");
                        tunnelResult = getOrRequestTunnelCredentials(appCtx, true);
                    }
                    if (!running) break;

                    String tunnelId = tunnelResult.get("id").getAsString();
                    String hostname = tunnelResult.get("hostname").getAsString();
                    String accountTag = tunnelResult.get("account_tag").getAsString();
                    String secret = tunnelResult.get("secret").getAsString();
                    String publicUrl = "https://" + hostname;

                    File credsFile = new File(appCtx.getFilesDir(), "cf_quick_creds.json");
                    JsonObject creds = new JsonObject();
                    creds.addProperty("AccountTag", accountTag);
                    creds.addProperty("TunnelID", tunnelId);
                    creds.addProperty("TunnelSecret", secret);
                    writeUtf8(credsFile, creds.toString());

                    File configFile = new File(appCtx.getFilesDir(), "cf_quick_config.yml");
                    String yaml = "tunnel: " + tunnelId + "\n"
                            + "credentials-file: " + credsFile.getAbsolutePath() + "\n"
                            + "ingress:\n"
                            + "  - service: http://127.0.0.1:" + localPort + "\n";
                    writeUtf8(configFile, yaml);

                    emit(true, "Connecting secure endpoint...", "");

                    List<String> cmd = new ArrayList<>();
                    cmd.add(bin.getAbsolutePath());
                    cmd.add("tunnel");
                    cmd.add("--no-autoupdate");
                    cmd.add("--protocol");
                    cmd.add("http2");
                    cmd.add("--edge-ip-version");
                    cmd.add("4");
                    cmd.add("--ha-connections");
                    cmd.add("1");
                    cmd.add("--retries");
                    cmd.add("2");
                    cmd.add("--grace-period");
                    cmd.add("2s");
                    for (String edge : edgeAddrs) {
                        cmd.add("--edge");
                        cmd.add(edge);
                    }
                    cmd.add("--config");
                    cmd.add(configFile.getAbsolutePath());
                    cmd.add("run");
                    cmd.add(tunnelId);

                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.redirectErrorStream(true);
                    pb.environment().put("HOME", appCtx.getFilesDir().getAbsolutePath());
                    pb.environment().put("TMPDIR", appCtx.getCacheDir().getAbsolutePath());
                    pb.environment().put("SSL_CERT_DIR", "/system/etc/security/cacerts");

                    Process proc = pb.start();
                    this.process = proc;
                    Log.d(TAG_CLOUDFLARE, "Starting cloudflare process with cmd: " + cmd);

                    final AtomicBoolean announcedOnline = new AtomicBoolean(false);
                    final AtomicBoolean fatalErrorHit = new AtomicBoolean(false);
                    final AtomicReference<String> lastErrorLine = new AtomicReference<>("");
                    final CountDownLatch readyOrFailLatch = new CountDownLatch(1);

                    Thread readerThread = new Thread(() -> {
                        try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                String trimmed = line.trim();
                                String lower = trimmed.toLowerCase(Locale.US);
                                Log.d(TAG_CLOUDFLARE, "[out] " + trimmed);
                                if (!announcedOnline.get() && (trimmed.contains("Registered tunnel connection")
                                        || (trimmed.contains("Connection ") && lower.contains("registered"))
                                        || (lower.contains("connected") && lower.contains("tunnel")))) {
                                    if (announcedOnline.compareAndSet(false, true)) {
                                        markCredentialsConnected(appCtx);
                                        emit(true, "ONLINE • " + publicUrl + "/mcp", publicUrl);
                                        readyOrFailLatch.countDown();
                                    }
                                }
                                if (!trimmed.isEmpty() && (trimmed.contains("ERR") || lower.contains("error") || lower.contains("failed"))) {
                                    lastErrorLine.set(trimmed);
                                    Log.e(TAG_CLOUDFLARE, "[error-line] " + trimmed);
                                    if (!announcedOnline.get() && (lower.contains("unauthorized")
                                            || lower.contains("invalid tunnel")
                                            || lower.contains("tunnel not found")
                                            || lower.contains("401")
                                            || lower.contains("404")
                                            || lower.contains("authentication")
                                            || lower.contains("not registered"))) {
                                        fatalErrorHit.set(true);
                                        readyOrFailLatch.countDown();
                                    }
                                }
                            }
                        } catch (Exception e) {
                            Log.w(TAG_CLOUDFLARE, "Error reading cloudflare process output", e);
                        } finally {
                            readyOrFailLatch.countDown();
                        }
                    }, "Sketchware-CF-Reader");
                    readerThread.setDaemon(true);
                    readerThread.start();

                    long timeoutMs = (!forceNew && attempt == 0) ? REUSE_CONNECT_TIMEOUT_MS : FRESH_CONNECT_TIMEOUT_MS;
                    try {
                        readyOrFailLatch.await(timeoutMs, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {
                    }

                    if (!announcedOnline.get()) {
                        try {
                            proc.destroyForcibly();
                        } catch (Exception ignored) {
                        }
                        try {
                            readerThread.join(500);
                        } catch (Exception ignored) {
                        }
                        this.process = null;

                        if (!running) break;

                        if (attempt == 0 && !forceNew) {
                            clearSavedCredentials(appCtx);
                            domainRenewed = true;
                            forceNew = true;
                            continue;
                        } else if (attempt == 0 && fatalErrorHit.get()) {
                            clearSavedCredentials(appCtx);
                            domainRenewed = true;
                            continue;
                        } else {
                            String err = lastErrorLine.get();
                            String detail = err.isEmpty() ? "connection timeout" : truncate(err, 120);
                            emit(false, "Bridge failed (" + detail + ")", "");
                            break;
                        }
                    } else {
                        try {
                            proc.waitFor();
                        } catch (InterruptedException ignored) {
                        }
                        this.process = null;

                        if (running) {
                            int exitCode = proc.exitValue();
                            String err = lastErrorLine.get();
                            String detail = err.isEmpty() ? ("exit " + exitCode) : ("exit " + exitCode + ": " + truncate(err, 120));
                            emit(false, "Bridge stopped (" + detail + ")", "");
                        }
                        break;
                    }
                }
            } catch (Exception e) {
                Log.e(TAG_CLOUDFLARE, "Fatal error in startCloudflare", e);
                String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                emit(false, "Bridge error: " + truncate(msg, 120), "");
            } finally {
                Process p = this.process;
                this.process = null;
                if (p != null) {
                    try {
                        p.destroyForcibly();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    private void killCurrentProcessOnly() {
        Process p = this.process;
        this.process = null;
        if (p != null) {
            try {
                p.destroy();
            } catch (Exception ignored) {
            }
        }
    }

    public void stop() {
        session.incrementAndGet();
        running = false;
        activeProvider = null;
        killCurrentProcessOnly();
        emit(false, "OFFLINE", "");
    }

    private static JsonObject requestQuickTunnelFromApi() throws IOException {
        Request request = new Request.Builder()
                .url("https://api.trycloudflare.com/tunnel")
                .post(RequestBody.create("{}", JSON_MEDIA))
                .header("Accept", "application/json")
                .header("User-Agent", "cloudflared/2025.1.0")
                .build();

        try (Response response = API_HTTP.newCall(request).execute()) {
            ResponseBody respBodyObj = response.body();
            String respBody = respBodyObj != null ? respBodyObj.string() : "";
            if (!response.isSuccessful()) {
                throw new IOException("Quick Tunnel API HTTP " + response.code() + ": " + truncate(respBody, 100));
            }
            JsonObject root = JsonParser.parseString(respBody).getAsJsonObject();
            if (!root.has("result") || !root.get("result").isJsonObject()) {
                throw new IOException("Invalid Quick Tunnel API response");
            }
            return root.getAsJsonObject("result");
        }
    }

    private List<String> resolveCloudflareEdgesFast(Context ctx) {
        List<String> mem = this.cachedEdgesMem;
        if (mem != null && !mem.isEmpty()) {
            parallelPool.execute(() -> refreshEdgeIpsInBackground(ctx));
            return mem;
        }
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY_CACHED_EDGES, null);
        if (saved != null && !saved.isEmpty()) {
            List<String> parsed = new ArrayList<>();
            for (String item : saved.split(",")) {
                String trimmed = item.trim();
                if (!trimmed.isEmpty()) parsed.add(trimmed);
            }
            if (!parsed.isEmpty()) {
                this.cachedEdgesMem = parsed;
                parallelPool.execute(() -> refreshEdgeIpsInBackground(ctx));
                return parsed;
            }
        }
        List<String> live = resolveCloudflareEdgesParallel();
        saveEdgeCache(ctx, live);
        return live;
    }

    private void refreshEdgeIpsInBackground(Context ctx) {
        try {
            List<String> live = resolveCloudflareEdgesParallel();
            if (!live.isEmpty()) {
                saveEdgeCache(ctx, live);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveEdgeCache(Context ctx, List<String> edges) {
        if (edges == null || edges.isEmpty()) return;
        this.cachedEdgesMem = new ArrayList<>(edges);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < edges.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(edges.get(i));
        }
        ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_EDGES, sb.toString())
                .apply();
    }

    private List<String> resolveCloudflareEdgesParallel() {
        Future<List<String>> f1 = parallelPool.submit(() -> lookupRegion("region1.v2.argotunnel.com"));
        Future<List<String>> f2 = parallelPool.submit(() -> lookupRegion("region2.v2.argotunnel.com"));

        List<String> edges = new ArrayList<>();
        try {
            List<String> r1 = f1.get(2, TimeUnit.SECONDS);
            if (r1 != null) edges.addAll(r1);
        } catch (Exception ignored) {
        }
        if (edges.size() < 2) {
            try {
                List<String> r2 = f2.get(1500, TimeUnit.MILLISECONDS);
                if (r2 != null) {
                    for (String e : r2) {
                        if (!edges.contains(e)) edges.add(e);
                        if (edges.size() >= 2) break;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (edges.isEmpty()) {
            return new ArrayList<>(FALLBACK_EDGES);
        }
        return edges.size() > 2 ? edges.subList(0, 2) : edges;
    }

    private static List<String> lookupRegion(String host) {
        List<String> out = new ArrayList<>();
        try {
            InetAddress[] addrs = InetAddress.getAllByName(host);
            for (InetAddress addr : addrs) {
                if (addr instanceof Inet4Address) {
                    out.add(addr.getHostAddress() + ":7844");
                    if (out.size() >= 2) break;
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void writeUtf8(File file, String text) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private static String extractNgrokError(String rawLine) {
        if (rawLine == null || rawLine.trim().isEmpty()) return "ngrok tunnel failed";
        String line = rawLine.trim();
        String lower = line.toLowerCase(Locale.US);

        if (lower.contains("authentication failed") || lower.contains("invalid authtoken") || lower.contains("err_ngrok_105")) {
            return "Authentication failed: Invalid ngrok authtoken";
        }
        if (lower.contains("authtoken is required") || lower.contains("err_ngrok_108")) {
            return "Authentication failed: Authtoken is required";
        }
        if (lower.contains("not authorized to use") || lower.contains("err_ngrok_3200")) {
            return "Domain failed: You are not authorized to use this ngrok domain";
        }
        if (lower.contains("err_ngrok_4018")) {
            return "Domain failed: Endpoint domain is invalid or not assigned to your account";
        }
        if (lower.contains("err_ngrok_333") || lower.contains("err_ngrok_324") || lower.contains("already bound") || lower.contains("already in use")) {
            return "Domain failed: Domain is already in use by another active tunnel";
        }

        int errIdx = line.indexOf("err=\"");
        if (errIdx != -1) {
            int start = errIdx + 5;
            int end = line.indexOf("\"", start);
            if (end > start) {
                String msg = line.substring(start, end).replace("\\n", " ").replace("\\t", " ").trim();
                if (!msg.isEmpty()) return truncate(msg, 120);
            } else {
                String msg = line.substring(start).replace("\\n", " ").replace("\\t", " ").trim();
                if (!msg.isEmpty()) return truncate(msg, 120);
            }
        }

        int msgIdx = line.indexOf("msg=\"");
        if (msgIdx != -1) {
            int start = msgIdx + 5;
            int end = line.indexOf("\"", start);
            if (end > start) {
                String msg = line.substring(start, end).replace("\\n", " ").replace("\\t", " ").trim();
                if (!msg.isEmpty() && !msg.toLowerCase(Locale.US).contains("no configuration file")) {
                    return truncate(msg, 120);
                }
            }
        }

        return truncate(line, 120);
    }

    private File ensureBinaryInternal(Context ctx, boolean emitProgress) throws Exception {
        File bin = new File(ctx.getFilesDir(), "cloudflared");
        if (bin.exists() && bin.length() > 1_000_000L) {
            makeExecutable(bin);
            return bin;
        }

        // Try extracting from bundled APK assets first (if bundled)
        String primaryAbi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
        String abiShort = primaryAbi.contains("arm64") ? "arm64" :
                (primaryAbi.contains("v7a") || primaryAbi.contains("arm")) ? "arm" :
                primaryAbi.contains("64") ? "amd64" : "386";

        String[] candidateAssets = new String[]{
                "cloudflared-" + abiShort,
                "bin/cloudflared-" + abiShort,
                "cloudflared",
                "bin/cloudflared"
        };

        for (String assetName : candidateAssets) {
            try (InputStream in = ctx.getAssets().open(assetName)) {
                Log.d(TAG_CLOUDFLARE, "Found bundled cloudflared asset: " + assetName);
                if (emitProgress && running) {
                    emit(true, "Extracting bundled AI Bridge engine...", "");
                }
                File tmpBin = new File(ctx.getFilesDir(), "cloudflared.tmp");
                if (tmpBin.exists()) tmpBin.delete();

                try (FileOutputStream fos = new FileOutputStream(tmpBin)) {
                    byte[] buf = new byte[65536];
                    int len;
                    while ((len = in.read(buf)) > 0) {
                        fos.write(buf, 0, len);
                    }
                }

                if (tmpBin.exists() && tmpBin.length() > 1_000_000L) {
                    if (bin.exists()) bin.delete();
                    if (tmpBin.renameTo(bin)) {
                        makeExecutable(bin);
                        Log.d(TAG_CLOUDFLARE, "Successfully installed bundled cloudflared binary (" + bin.length() + " bytes)");
                        return bin;
                    }
                }
            } catch (IOException ignored) {
                // Asset not found, try next candidate
            } catch (Exception e) {
                Log.w(TAG_CLOUDFLARE, "Failed to extract bundled cloudflared asset " + assetName + ": " + e.getMessage());
            }
        }

        List<String> downloadUrls = resolveCloudflareDownloadUrls();
        if (emitProgress && running) {
            emit(true, "Setting up AI Bridge engine...", "");
        }

        File tmp = new File(ctx.getFilesDir(), "cloudflared.tmp");
        IOException lastError = null;
        boolean downloadSuccess = false;

        for (String downloadUrl : downloadUrls) {
            if (tmp.exists()) tmp.delete();
            Log.d(TAG_CLOUDFLARE, "Trying cloudflared download URL: " + downloadUrl);

            Request request = new Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "Sketchware-Plus-MCP")
                    .build();

            try (Response response = DOWNLOAD_HTTP.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    lastError = new IOException("Engine setup failed: HTTP " + response.code() + " from " + downloadUrl);
                    continue;
                }
                ResponseBody body = response.body();
                long total = body.contentLength();
                long downloaded = 0;
                int lastPct = -1;
                try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        downloaded += n;
                        if (running && total > 0) {
                            int pct = (int) ((downloaded * 100L) / total);
                            if (pct != lastPct && pct % 5 == 0) {
                                lastPct = pct;
                                emit(true, "Setting up AI Bridge engine (" + pct + "%)...", "");
                            }
                        }
                    }
                }
                if (tmp.exists() && tmp.length() > 1_000_000L) {
                    downloadSuccess = true;
                    break;
                }
            } catch (Exception e) {
                Log.w(TAG_CLOUDFLARE, "Cloudflare download failed from " + downloadUrl + ": " + e.getMessage());
                lastError = e instanceof IOException ? (IOException) e : new IOException(e.getMessage(), e);
            }
        }

        if (!downloadSuccess) {
            throw lastError != null ? lastError : new IOException("Failed to download cloudflared binary from any mirror");
        }

        if (bin.exists()) bin.delete();
        if (!tmp.renameTo(bin)) {
            throw new IOException("Failed to complete AI Bridge setup");
        }
        makeExecutable(bin);
        return bin;
    }

    private File ensureNgrokBinaryInternal(Context ctx, boolean emitProgress) throws Exception {
        File nativeNgrok = new File(ctx.getApplicationInfo().nativeLibraryDir, "libngrok.so");
        if (nativeNgrok.exists() && nativeNgrok.length() > 1_000_000L) {
            makeExecutable(nativeNgrok);
            return nativeNgrok;
        }

        File bin = new File(ctx.getFilesDir(), "ngrok");
        File marker = new File(ctx.getFilesDir(), "ngrok_v3_39_installed");
        File oldMarker = new File(ctx.getFilesDir(), "ngrok_v3_installed");
        File oldMarker31 = new File(ctx.getFilesDir(), "ngrok_v3_31_installed");
        File oldMarker33 = new File(ctx.getFilesDir(), "ngrok_v3_33_installed");
        if (oldMarker.exists()) oldMarker.delete();
        if (oldMarker31.exists()) oldMarker31.delete();
        if (oldMarker33.exists()) oldMarker33.delete();

        boolean valid = bin.exists() && marker.exists() && bin.length() > 1_000_000L;
        if (valid) {
            try {
                ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(), "version");
                pb.redirectErrorStream(true);
                pb.environment().put("HOME", ctx.getFilesDir().getAbsolutePath());
                pb.environment().put("TMPDIR", ctx.getCacheDir().getAbsolutePath());
                pb.environment().put("USER", "sketchware");
                Process p = pb.start();
                boolean isV3 = false;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String lower = line.toLowerCase(Locale.US);
                        if (lower.contains("version 3.")) {
                            isV3 = true;
                            break;
                        }
                        if (lower.contains("version 2.")) {
                            isV3 = false;
                            break;
                        }
                    }
                }
                p.waitFor();
                if (!isV3) {
                    Log.w(TAG_NGROK, "Cached ngrok binary is not v3. Re-downloading v3...");
                    valid = false;
                }
            } catch (Exception e) {
                Log.w(TAG_NGROK, "Failed to check ngrok version, re-downloading...", e);
                valid = false;
            }
        }

        if (valid) {
            makeExecutable(bin);
            return bin;
        }

        if (bin.exists()) bin.delete();
        if (marker.exists()) marker.delete();

        if (emitProgress && running) {
            emit(true, "First-time setup: Initializing ngrok v3...", "");
        }

        // Try extracting from bundled APK assets first (if bundled)
        String primaryAbi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
        String abiShort = primaryAbi.contains("arm64") ? "arm64" :
                (primaryAbi.contains("v7a") || primaryAbi.contains("arm")) ? "arm" :
                primaryAbi.contains("64") ? "amd64" : "386";

        String[] candidateAssets = new String[]{
                "ngrok-" + abiShort + ".tgz",
                "ngrok-" + abiShort + ".zip",
                "bin/ngrok-" + abiShort + ".tgz",
                "bin/ngrok-" + abiShort + ".zip",
                "ngrok.tgz",
                "ngrok.zip",
                "ngrok",
                "bin/ngrok"
        };

        for (String assetName : candidateAssets) {
            try (InputStream in = ctx.getAssets().open(assetName)) {
                Log.d(TAG_NGROK, "Found bundled ngrok asset: " + assetName);
                if (emitProgress && running) {
                    emit(true, "First-time setup: Extracting bundled ngrok v3 engine...", "");
                }
                File tmpBin = new File(ctx.getFilesDir(), "ngrok.tmp");
                if (tmpBin.exists()) tmpBin.delete();

                if (assetName.endsWith(".zip")) {
                    try (ZipInputStream zis = new ZipInputStream(in)) {
                        ZipEntry entry;
                        while ((entry = zis.getNextEntry()) != null) {
                            if ("ngrok".equals(entry.getName()) || entry.getName().endsWith("/ngrok")) {
                                try (FileOutputStream fos = new FileOutputStream(tmpBin)) {
                                    byte[] buf = new byte[65536];
                                    int len;
                                    while ((len = zis.read(buf)) > 0) {
                                        fos.write(buf, 0, len);
                                    }
                                }
                                break;
                            }
                        }
                    }
                } else if (assetName.endsWith(".tgz") || assetName.endsWith(".tar.gz")) {
                    extractNgrokFromTgz(in, tmpBin);
                } else {
                    try (FileOutputStream fos = new FileOutputStream(tmpBin)) {
                        byte[] buf = new byte[65536];
                        int len;
                        while ((len = in.read(buf)) > 0) {
                            fos.write(buf, 0, len);
                        }
                    }
                }

                if (tmpBin.exists() && tmpBin.length() > 1_000_000L) {
                    if (bin.exists()) bin.delete();
                    if (tmpBin.renameTo(bin)) {
                        makeExecutable(bin);
                        try {
                            marker.createNewFile();
                        } catch (Exception ignored) {
                        }
                        if (emitProgress && running) {
                            emit(true, "First-time setup complete! Starting ngrok...", "");
                        }
                        Log.d(TAG_NGROK, "Successfully installed bundled ngrok binary (" + bin.length() + " bytes)");
                        return bin;
                    }
                }
            } catch (IOException ignored) {
                // Asset not found, try next candidate
            } catch (Exception e) {
                Log.w(TAG_NGROK, "Failed to extract bundled ngrok asset " + assetName + ": " + e.getMessage());
            }
        }

        List<String> downloadUrls = resolveNgrokDownloadUrls();
        Exception lastError = null;

        for (String downloadUrl : downloadUrls) {
            Log.d(TAG_NGROK, "Trying ngrok binary download URL: " + downloadUrl);
            if (emitProgress && running) {
                emit(true, "First-time setup: Downloading ngrok v3 engine...", "");
            }

            boolean isZip = downloadUrl.endsWith(".zip");
            File archiveTmp = new File(ctx.getFilesDir(), isZip ? "ngrok.zip" : "ngrok.tgz");
            if (archiveTmp.exists()) archiveTmp.delete();

            Request request = new Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "curl/7.68.0")
                    .build();

            try (Response response = DOWNLOAD_HTTP.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    Log.w(TAG_NGROK, "Download URL failed with HTTP " + response.code() + ": " + downloadUrl);
                    lastError = new IOException("HTTP " + response.code() + " from " + downloadUrl);
                    continue;
                }
                ResponseBody body = response.body();
                long total = body.contentLength();
                long downloaded = 0;
                int lastPct = -1;

                try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(archiveTmp)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        downloaded += n;
                        if (running && total > 0) {
                            int pct = (int) ((downloaded * 100L) / total);
                            if (pct != lastPct && pct % 2 == 0) {
                                lastPct = pct;
                                emit(true, "First-time setup: Downloading ngrok v3 engine (" + pct + "%)...", "");
                            }
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG_NGROK, "Download failed from " + downloadUrl + ": " + e.getMessage());
                lastError = e;
                continue;
            }

            File tmpBin = new File(ctx.getFilesDir(), "ngrok.tmp");
            if (tmpBin.exists()) tmpBin.delete();

            if (emitProgress && running) {
                emit(true, "First-time setup: Unpacking ngrok v3 engine...", "");
            }

            try {
                if (isZip) {
                    try (ZipInputStream zis = new ZipInputStream(new FileInputStream(archiveTmp))) {
                        ZipEntry entry;
                        while ((entry = zis.getNextEntry()) != null) {
                            if ("ngrok".equals(entry.getName()) || entry.getName().endsWith("/ngrok")) {
                                try (FileOutputStream fos = new FileOutputStream(tmpBin)) {
                                    byte[] buf = new byte[65536];
                                    int len;
                                    while ((len = zis.read(buf)) > 0) {
                                        fos.write(buf, 0, len);
                                    }
                                }
                                break;
                            }
                        }
                    }
                } else {
                    try (FileInputStream fis = new FileInputStream(archiveTmp)) {
                        extractNgrokFromTgz(fis, tmpBin);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG_NGROK, "Archive extraction failed for " + downloadUrl + ": " + e.getMessage());
                lastError = e;
                continue;
            } finally {
                if (archiveTmp.exists()) archiveTmp.delete();
            }

            if (tmpBin.exists() && tmpBin.length() > 1_000_000L) {
                if (bin.exists()) bin.delete();
                if (tmpBin.renameTo(bin)) {
                    makeExecutable(bin);
                    try {
                        marker.createNewFile();
                    } catch (Exception ignored) {
                    }
                    Log.d(TAG_NGROK, "Successfully installed ngrok v3 binary (" + bin.length() + " bytes)");
                    return bin;
                }
            }
        }

        throw lastError != null ? lastError : new IOException("Failed to download ngrok binary from any mirror");
    }

    private static void extractNgrokFromTgz(InputStream rawIn, File targetFile) throws IOException {
        try (GZIPInputStream gzis = new GZIPInputStream(rawIn)) {
            byte[] header = new byte[512];
            while (true) {
                int bytesRead = readFully(gzis, header, 0, 512);
                if (bytesRead < 512) {
                    break;
                }
                boolean allZero = true;
                for (byte b : header) {
                    if (b != 0) {
                        allZero = false;
                        break;
                    }
                }
                if (allZero) {
                    break;
                }

                StringBuilder nameSb = new StringBuilder();
                for (int i = 0; i < 100; i++) {
                    if (header[i] == 0) break;
                    nameSb.append((char) header[i]);
                }
                String name = nameSb.toString();

                StringBuilder sizeSb = new StringBuilder();
                for (int i = 124; i < 136; i++) {
                    if (header[i] == 0 || header[i] == ' ') break;
                    if (header[i] >= '0' && header[i] <= '7') {
                        sizeSb.append((char) header[i]);
                    }
                }
                long size = 0;
                if (sizeSb.length() > 0) {
                    try {
                        size = Long.parseLong(sizeSb.toString(), 8);
                    } catch (Exception ignored) {
                    }
                }

                long blocks = (size + 511) / 512;
                long dataBytes = blocks * 512;

                if (name.equals("ngrok") || name.endsWith("/ngrok")) {
                    try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                        byte[] chunk = new byte[8192];
                        long remaining = size;
                        while (remaining > 0) {
                            int toRead = (int) Math.min(chunk.length, remaining);
                            int read = readFully(gzis, chunk, 0, toRead);
                            if (read <= 0) break;
                            fos.write(chunk, 0, read);
                            remaining -= read;
                        }
                    }
                    long skipped = dataBytes - size;
                    while (skipped > 0) {
                        long skip = gzis.skip(skipped);
                        if (skip <= 0) break;
                        skipped -= skip;
                    }
                    return;
                } else {
                    long skipped = dataBytes;
                    while (skipped > 0) {
                        long skip = gzis.skip(skipped);
                        if (skip <= 0) break;
                        skipped -= skip;
                    }
                }
            }
        }
    }

    private static int readFully(InputStream in, byte[] b, int off, int len) throws IOException {
        int totalRead = 0;
        while (totalRead < len) {
            int read = in.read(b, off + totalRead, len - totalRead);
            if (read == -1) {
                break;
            }
            totalRead += read;
        }
        return totalRead;
    }

    private static String ensureCaCertBundle(Context ctx) {
        File bundle = new File(ctx.getFilesDir(), "ca-certificates.crt");
        if (bundle.exists() && bundle.length() > 10_000L) {
            return bundle.getAbsolutePath();
        }
        try {
            File cacertsDir = new File("/system/etc/security/cacerts");
            if (!cacertsDir.exists() || !cacertsDir.isDirectory()) {
                cacertsDir = new File("/apex/com.android.conscrypt/cacerts");
            }
            if (cacertsDir.exists() && cacertsDir.isDirectory()) {
                File[] files = cacertsDir.listFiles();
                if (files != null && files.length > 0) {
                    try (FileOutputStream fos = new FileOutputStream(bundle)) {
                        byte[] buf = new byte[8192];
                        for (File f : files) {
                            if (f.isFile() && f.getName().endsWith(".0")) {
                                try (FileInputStream fis = new FileInputStream(f)) {
                                    int n;
                                    while ((n = fis.read(buf)) > 0) {
                                        fos.write(buf, 0, n);
                                    }
                                    fos.write('\n');
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return bundle.exists() && bundle.length() > 0 ? bundle.getAbsolutePath() : null;
    }

    private static void makeExecutable(File file) {
        try {
            Os.chmod(file.getAbsolutePath(), 0755);
        } catch (Throwable ignored) {
            file.setExecutable(true, false);
        }
    }

    private static List<String> resolveCloudflareDownloadUrls() {
        String abis = Arrays.toString(Build.SUPPORTED_ABIS);
        List<String> urls = new ArrayList<>();
        if (abis.contains("arm64-v8a")) {
            urls.add("https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-arm64");
            urls.add("https://github.com/cloudflare/cloudflared/releases/download/2025.2.1/cloudflared-linux-arm64");
        } else if (abis.contains("armeabi-v7a") || abis.contains("arm")) {
            urls.add("https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-arm");
            urls.add("https://github.com/cloudflare/cloudflared/releases/download/2025.2.1/cloudflared-linux-arm");
        } else if (abis.contains("x86_64")) {
            urls.add("https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64");
            urls.add("https://github.com/cloudflare/cloudflared/releases/download/2025.2.1/cloudflared-linux-amd64");
        } else {
            urls.add("https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-386");
            urls.add("https://github.com/cloudflare/cloudflared/releases/download/2025.2.1/cloudflared-linux-386");
        }
        return urls;
    }

    private static List<String> resolveNgrokDownloadUrls() {
        String abis = Arrays.toString(Build.SUPPORTED_ABIS);
        List<String> urls = new ArrayList<>();
        if (abis.contains("arm64-v8a")) {
            urls.add("https://bin.ngrok.com/a/5Ma9BWahbfU/ngrok-v3-3.39.14-linux-arm64.zip");
            urls.add("https://bin.ngrok.com/a/fHFXnkSsn7G/ngrok-v3-3.39.13-linux-arm64.zip");
            urls.add("https://bin.ngrok.com/a/a9L8csj7uDK/ngrok-v3-3.39.12-linux-arm64.zip");
            urls.add("https://bin.ngrok.com/a/8fXwBhZTS73/ngrok-v3-3.38.0-linux-arm64.zip");
        } else if (abis.contains("armeabi-v7a")) {
            urls.add("https://bin.ngrok.com/a/3Kr8dzQCqGZ/ngrok-v3-3.37.6-linux-arm.zip");
            urls.add("https://bin.ngrok.com/a/gncJjNozwnB/ngrok-v3-3.39.11-linux-arm.zip");
            urls.add("https://bin.ngrok.com/a/e1ZDRcAxXJq/ngrok-v3-3.35.0-linux-arm.zip");
            urls.add("https://bin.ngrok.com/a/bhCsW1ZRLt7/ngrok-v3-3.34.0-linux-arm.zip");
        } else if (abis.contains("x86_64")) {
            urls.add("https://bin.ngrok.com/a/cghgUWiCADZ/ngrok-v3-3.39.9-linux-amd64.zip");
            urls.add("https://bin.ngrok.com/a/mMUs6EDLfv5/ngrok-v3-3.39.4-linux-amd64.zip");
            urls.add("https://bin.ngrok.com/a/biFyRNUT1PW/ngrok-v3-3.37.6-linux-amd64.zip");
        } else {
            urls.add("https://bin.ngrok.com/a/29nYpoD8MZ5/ngrok-v3-3.39.0-linux-386.zip");
            urls.add("https://bin.ngrok.com/a/cSFcrLuXJZ/ngrok-v3-3.37.2-linux-386.zip");
            urls.add("https://bin.ngrok.com/a/fqLa2x6jbv7/ngrok-v3-3.37.6-linux-386.zip");
        }
        return urls;
    }
}
