package sketchware.plus.ai.mcp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.system.Os;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Inbuilt Cloudflare Quick Tunnel for Android:
 *  1) Persists Quick Tunnel credentials (tunnelId, hostname, accountTag, secret) in SharedPreferences.
 *  2) Reuses the same subdomain URL across restarts so AI assistants never lose connection.
 *  3) Resolves Cloudflare edge IPs natively in Java and passes --edge <ip>:7844 --protocol http2.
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

    private static final TunnelManager INSTANCE = new TunnelManager();

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile Process process;
    private volatile boolean running;
    private volatile boolean domainRenewed;
    private volatile String statusText = "OFFLINE";
    private volatile String publicBaseUrl = "";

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
        ctx.getApplicationContext().getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE).edit().clear().apply();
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

    private JsonObject getOrRequestTunnelCredentials(Context ctx, boolean forceNew) throws IOException {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_TUNNEL, Context.MODE_PRIVATE);
        if (!forceNew) {
            String savedId = sp.getString(KEY_TUNNEL_ID, null);
            String savedHost = sp.getString(KEY_HOSTNAME, null);
            String savedAccount = sp.getString(KEY_ACCOUNT_TAG, null);
            String savedSecret = sp.getString(KEY_SECRET, null);
            if (savedId != null && savedHost != null && savedAccount != null && savedSecret != null) {
                JsonObject res = new JsonObject();
                res.addProperty("id", savedId);
                res.addProperty("hostname", savedHost);
                res.addProperty("account_tag", savedAccount);
                res.addProperty("secret", savedSecret);
                return res;
            }
        }

        JsonObject result = requestQuickTunnelFromApi();
        try {
            String id = result.get("id").getAsString();
            String host = result.get("hostname").getAsString();
            String account = result.get("account_tag").getAsString();
            String secret = result.get("secret").getAsString();
            sp.edit()
                    .putString(KEY_TUNNEL_ID, id)
                    .putString(KEY_HOSTNAME, host)
                    .putString(KEY_ACCOUNT_TAG, account)
                    .putString(KEY_SECRET, secret)
                    .apply();
        } catch (Exception ignored) {
        }
        return result;
    }

    public void start(Context context, int localPort) {
        if (running) return;
        final Context appCtx = context.getApplicationContext();
        emit(true, "Initializing AI Remote Bridge...", "");

        executor.execute(() -> {
            try {
                File bin = ensureBinary(appCtx);
                if (!running) return;

                boolean forceNew = false;
                for (int attempt = 0; attempt < 2; attempt++) {
                    emit(true, forceNew ? "Generating new endpoint..." : "Preparing secure endpoint...", "");
                    JsonObject tunnelResult = getOrRequestTunnelCredentials(appCtx, forceNew);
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

                    // Resolve Cloudflare Edge IPs
                    emit(true, "Connecting to secure network...", "");
                    List<String> edgeAddrs = resolveCloudflareEdges();

                    List<String> cmd = new ArrayList<>();
                    cmd.add(bin.getAbsolutePath());
                    cmd.add("tunnel");
                    cmd.add("--no-autoupdate");
                    cmd.add("--protocol");
                    cmd.add("http2");
                    cmd.add("--edge-ip-version");
                    cmd.add("4");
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

                    final boolean[] announcedOnline = {false};
                    final String[] lastErrorLine = {""};

                    Thread readerThread = new Thread(() -> {
                        try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                String trimmed = line.trim();
                                if (!announcedOnline[0] && (trimmed.contains("Registered tunnel connection")
                                        || trimmed.contains("Connection ") && trimmed.contains("registered")
                                        || (trimmed.contains("connected") && trimmed.contains("tunnel")))) {
                                    announcedOnline[0] = true;
                                    emit(true, "ONLINE • " + publicUrl + "/mcp", publicUrl);
                                }
                                if (!trimmed.isEmpty() && (trimmed.contains("ERR") || trimmed.contains("error") || trimmed.contains("failed"))) {
                                    lastErrorLine[0] = trimmed;
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    });
                    readerThread.start();

                    // Wait for connection with a 20-second timeout to prevent hanging forever
                    long startTime = System.currentTimeMillis();
                    while (running && !announcedOnline[0] && proc.isAlive()) {
                        if (System.currentTimeMillis() - startTime > 20_000) {
                            break;
                        }
                        try {
                            Thread.sleep(200);
                        } catch (InterruptedException e) {
                            break;
                        }
                    }

                    if (!announcedOnline[0]) {
                        try {
                            proc.destroyForcibly();
                        } catch (Exception ignored) {
                        }
                        try {
                            readerThread.join(1000);
                        } catch (Exception ignored) {
                        }
                        this.process = null;

                        if (!running) break;

                        if (attempt == 0) {
                            clearSavedCredentials(appCtx);
                            domainRenewed = true;
                            forceNew = true;
                            continue;
                        } else {
                            String detail = lastErrorLine[0].isEmpty() ? "connection timeout" : truncate(lastErrorLine[0], 120);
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
                            String detail = lastErrorLine[0].isEmpty() ? ("exit " + exitCode) : ("exit " + exitCode + ": " + truncate(lastErrorLine[0], 120));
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
        HttpURLConnection conn = (HttpURLConnection) new URL("https://api.trycloudflare.com/tunnel").openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20_000);
        conn.setReadTimeout(20_000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "cloudflared/2025.1.0");
        try (OutputStream os = conn.getOutputStream()) {
            os.write("{}".getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String respBody = stream != null ? readAllUtf8(stream) : "";
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new IOException("Quick Tunnel API HTTP " + code + ": " + truncate(respBody, 100));
        }
        JsonObject root = JsonParser.parseString(respBody).getAsJsonObject();
        if (!root.has("result") || !root.get("result").isJsonObject()) {
            throw new IOException("Invalid Quick Tunnel API response");
        }
        return root.getAsJsonObject("result");
    }

    private static List<String> resolveCloudflareEdges() {
        List<String> edges = new ArrayList<>();
        String[] hosts = {"region1.v2.argotunnel.com", "region2.v2.argotunnel.com"};
        for (String host : hosts) {
            try {
                InetAddress[] addrs = InetAddress.getAllByName(host);
                for (InetAddress addr : addrs) {
                    if (addr instanceof Inet4Address) {
                        edges.add(addr.getHostAddress() + ":7844");
                        if (edges.size() >= 2) break;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (edges.isEmpty()) {
            edges.add("198.41.192.167:7844");
            edges.add("198.41.200.113:7844");
        }
        return edges;
    }

    private static void writeUtf8(File file, String text) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readAllUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private File ensureBinary(Context ctx) throws Exception {
        File bin = new File(ctx.getFilesDir(), "cloudflared");
        if (bin.exists() && bin.length() > 1_000_000L) {
            makeExecutable(bin);
            return bin;
        }

        String downloadUrl = resolveDownloadUrl();
        emit(true, "Setting up AI Bridge engine...", "");

        File tmp = new File(ctx.getFilesDir(), "cloudflared.tmp");
        if (tmp.exists()) tmp.delete();

        HttpURLConnection conn = openWithRedirects(downloadUrl);
        int code = conn.getResponseCode();
        if (code != 200) {
            throw new IOException("Engine setup failed: HTTP " + code);
        }

        long total = conn.getContentLengthLong();
        long downloaded = 0;
        int lastPct = -1;
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (!running) {
                    tmp.delete();
                    throw new IOException("Cancelled");
                }
                out.write(buf, 0, n);
                downloaded += n;
                if (total > 0) {
                    int pct = (int) ((downloaded * 100L) / total);
                    if (pct != lastPct && pct % 5 == 0) {
                        lastPct = pct;
                        emit(true, "Setting up AI Bridge engine (" + pct + "%)...", "");
                    }
                }
            }
        } finally {
            conn.disconnect();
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

    private static HttpURLConnection openWithRedirects(String urlStr) throws IOException {
        String current = urlStr;
        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20_000);
            conn.setReadTimeout(60_000);
            conn.setRequestProperty("User-Agent", "Sketchware-Plus-MCP");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location header");
                current = loc;
            } else {
                return conn;
            }
        }
        throw new IOException("Too many redirects while downloading cloudflared");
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