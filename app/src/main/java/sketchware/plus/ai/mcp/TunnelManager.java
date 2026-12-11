package sketchware.plus.ai.mcp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.system.Os;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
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

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * High-speed inbuilt Cloudflare Quick Tunnel for Android:
 *  1) Background pre-warming: pre-downloads cloudflared, caches edge IPs, and pre-allocates
 *     Quick Tunnel credentials when McpManagerActivity opens so Start is nearly instant.
 *  2) Parallel cold-start: fetches tunnel credentials and resolves edge IPs concurrently.
 *  3) Eliminates the 20s stale-credential hang with freshness tracking, fail-fast error
 *     detection, a 4.5s reuse timeout, and CountDownLatch instant readiness signaling.
 *  4) Uses --ha-connections 1 --protocol http2 --edge <ip>:7844 for rapid Android handshakes.
 */
public final class TunnelManager {

    public interface Listener {
        void onTunnelStateChanged(boolean running, String statusText, String publicBaseUrl);
    }

    private static final String PREFS_TUNNEL = "sketchware_tunnel_creds";
    private static final String KEY_TUNNEL_ID = "cf_tunnel_id";
    private static final String KEY_HOSTNAME = "cf_hostname";
    private static final String KEY_ACCOUNT_TAG = "cf_account_tag";
    private static final String KEY_SECRET = "cf_secret";
    private static final String KEY_CREATED_AT = "cf_created_at";
    private static final String KEY_LAST_CONNECTED_AT = "cf_last_connected_at";
    private static final String KEY_CACHED_EDGES = "cf_cached_edges";

    // Quick tunnels expire rapidly once disconnected; skip doomed reuse attempts if stale
    private static final long STALE_REUSE_MAX_AGE_MS = 15L * 60L * 1000L; // 15 minutes
    private static final long PREWARM_FRESH_MAX_AGE_MS = 10L * 60L * 1000L; // 10 minutes
    private static final long REUSE_CONNECT_TIMEOUT_MS = 4_500L;
    private static final long FRESH_CONNECT_TIMEOUT_MS = 12_000L;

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

    /**
     * Silently prepares cloudflared, edge IPs, and a fresh Quick Tunnel endpoint in the background
     * so tapping "Start AI Bridge" connects almost instantaneously.
     */
    public void prewarm(Context context) {
        if (context == null || running) return;
        final Context appCtx = context.getApplicationContext();

        // 1) Pre-load or refresh Cloudflare edge IPs asynchronously
        parallelPool.execute(() -> refreshEdgeIpsInBackground(appCtx));

        // 2) Pre-download cloudflared binary if not installed yet
        File existingBin = new File(appCtx.getFilesDir(), "cloudflared");
        if (!existingBin.exists() || existingBin.length() <= 1_000_000L) {
            getOrStartBinaryFuture(appCtx, false);
        }

        // 3) Pre-allocate fresh Quick Tunnel credentials if none exist or saved ones are stale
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
        // Reuse any in-flight prewarmed credential request instead of making a duplicate API call
        Future<JsonObject> future = getOrStartFreshCredsFuture(ctx);
        JsonObject res = future.get(12, TimeUnit.SECONDS);
        if (res != null) return res;
        return fetchAndSaveFreshCredentials(ctx);
    }

    public void start(Context context, int localPort) {
        if (running) return;
        final Context appCtx = context.getApplicationContext();
        emit(true, "Connecting AI Remote Bridge...", "");

        executor.execute(() -> {
            try {
                // Run binary verification, edge IP resolution, and credential fetch IN PARALLEL
                boolean hadSavedCreds = readSavedCredentials(appCtx) != null;
                boolean canReuseSaved = hasFreshSavedCredentials(appCtx, STALE_REUSE_MAX_AGE_MS);
                if (hadSavedCreds && !canReuseSaved) {
                    // Saved quick tunnel is too old and expired; generate a fresh one immediately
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

                    // Write credentials JSON & config YAML in app private filesDir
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
                                    // Fail fast if Cloudflare explicitly rejects expired/invalid quick tunnel credentials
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
                        } catch (Exception ignored) {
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
                            // Saved credentials failed or expired: switch to fresh credentials immediately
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

    public void stop() {
        running = false;
        Process p = this.process;
        this.process = null;
        if (p != null) {
            try {
                p.destroy();
            } catch (Exception ignored) {
            }
        }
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
            // Refresh asynchronously in background so next run stays up-to-date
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

    private File ensureBinaryInternal(Context ctx, boolean emitProgress) throws Exception {
        File bin = new File(ctx.getFilesDir(), "cloudflared");
        if (bin.exists() && bin.length() > 1_000_000L) {
            makeExecutable(bin);
            return bin;
        }

        String downloadUrl = resolveDownloadUrl();
        if (emitProgress && running) {
            emit(true, "Setting up AI Bridge engine...", "");
        }

        File tmp = new File(ctx.getFilesDir(), "cloudflared.tmp");
        if (tmp.exists()) tmp.delete();

        Request request = new Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "Sketchware-Plus-MCP")
                .build();

        try (Response response = DOWNLOAD_HTTP.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Engine setup failed: HTTP " + response.code());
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
        }

        if (bin.exists()) bin.delete();
        if (!tmp.renameTo(bin)) {
            throw new IOException("Failed to complete AI Bridge setup");
        }
        makeExecutable(bin);
        return bin;
    }

    private static void makeExecutable(File file) {
        try {
            Os.chmod(file.getAbsolutePath(), 0755);
        } catch (Throwable ignored) {
            file.setExecutable(true, false);
        }
    }

    private static String resolveDownloadUrl() {
        String abis = Arrays.toString(Build.SUPPORTED_ABIS);
        if (abis.contains("arm64-v8a")) {
            return "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-arm64";
        } else if (abis.contains("armeabi-v7a")) {
            return "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-arm";
        } else if (abis.contains("x86_64")) {
            return "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64";
        } else {
            return "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-386";
        }
    }
}