package sketchware.plus.ai.mcp;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Embedded localhost MCP (Model Context Protocol) JSON-RPC 2.0 server.
 * Supports:
 *  - Streamable HTTP (POST/GET/HEAD/DELETE /mcp), POST /messages, GET /sse, GET /health
 *  - MCP Protocol Version Negotiation (2025-11-25, 2025-06-18, 2025-03-26, 2024-11-05)
 *  - Full OAuth 2.1 Authorization Server (RFC 9728, RFC 8414, RFC 7591 DCR, PKCE S256, RFC 7009)
 *    for Google Gemini Web/Mobile App, Gemini Enterprise, Claude Web/Desktop, and ChatGPT
 *  - Direct API Key authentication via X-API-Key, Authorization: Bearer <key>, or ?api_key=<key>
 *    for Cursor, Windsurf, Gemini CLI, and custom agents
 *  - Full Browser CORS (Access-Control-Allow-Origin: *, Access-Control-Expose-Headers: *, WWW-Authenticate, ...)
 */
public final class McpServer {

    public interface StatusListener {
        void onStatusChanged(boolean running, int port, String scId, String error);
    }

    public static final int DEFAULT_PORT = 8765;
    public static final String DEFAULT_PROTOCOL_VERSION = "2025-06-18";
    public static final String LATEST_PROTOCOL_VERSION = "2025-11-25";
    private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS = new HashSet<>(Arrays.asList(
            "2025-11-25",
            "2025-06-18",
            "2025-03-26",
            "2024-11-05"
    ));

    private static final Gson GSON = new Gson();
    private static final McpServer INSTANCE = new McpServer();

    private final CopyOnWriteArrayList<StatusListener> listeners = new CopyOnWriteArrayList<>();
    private final McpOAuthManager oauthManager = new McpOAuthManager();
    private volatile ServerSocket serverSocket;
    private volatile ExecutorService workerPool;
    private volatile Thread acceptThread;
    private volatile boolean running;
    private volatile int currentPort = DEFAULT_PORT;
    private volatile String activeScId;
    private volatile String apiKey = "";
    private volatile String sessionId = UUID.randomUUID().toString();

    private McpServer() {
    }

    public static McpServer getInstance() {
        return INSTANCE;
    }

    public void init(Context context) {
        if (context != null) {
            oauthManager.init(context);
        }
    }

    public void onApiKeyChanged(String newApiKey) {
        String normalized = newApiKey != null ? newApiKey.trim() : "";
        if (!normalized.equals(this.apiKey)) {
            this.apiKey = normalized;
            oauthManager.revokeAllTokens();
        }
    }

    public McpOAuthManager getOAuthManager() {
        return oauthManager;
    }

    public void addStatusListener(StatusListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeStatusListener(StatusListener listener) {
        listeners.remove(listener);
    }

    public boolean isRunning() {
        return running;
    }

    public int getPort() {
        return currentPort;
    }

    public String getActiveScId() {
        return activeScId;
    }

    public void setActiveScId(String scId) {
        this.activeScId = scId;
        notifyStatus(null);
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getEndpointUrl() {
        return "http://127.0.0.1:" + currentPort + "/mcp";
    }

    public synchronized void start(String scId, int port, String authApiKey) throws IOException {
        String normalizedKey = authApiKey != null ? authApiKey.trim() : "";
        if (running) {
            if (port == currentPort
                    && scId != null && scId.equals(activeScId)
                    && normalizedKey.equals(this.apiKey)) {
                notifyStatus(null);
                return;
            }
            stop();
        }
        this.activeScId = scId;
        this.currentPort = port;
        this.apiKey = normalizedKey;
        this.sessionId = UUID.randomUUID().toString();
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 64);
        this.serverSocket = ss;
        this.workerPool = Executors.newCachedThreadPool();
        this.running = true;
        startAcceptLoop();
        notifyStatus(null);
    }

    private void startAcceptLoop() {
        this.acceptThread = new Thread(() -> {
            while (running) {
                ServerSocket ss = this.serverSocket;
                if (ss == null || ss.isClosed()) break;
                try {
                    Socket client = ss.accept();
                    ExecutorService pool = workerPool;
                    if (pool == null || pool.isShutdown()) {
                        pool = Executors.newCachedThreadPool();
                        workerPool = pool;
                    }
                    pool.execute(() -> handleClient(client));
                } catch (Throwable t) {
                    if (!running) break;
                    try { Thread.sleep(100); } catch (InterruptedException ignored) {}
                }
            }
        }, "Sketchware-MCP-Accept");
        this.acceptThread.setDaemon(true);
        this.acceptThread.start();
    }

    public synchronized void ensureAlive() {
        if (!running) return;
        boolean socketDead = (serverSocket == null || serverSocket.isClosed());
        boolean threadDead = (acceptThread == null || !acceptThread.isAlive());
        if (socketDead || threadDead) {
            try {
                if (serverSocket != null && !serverSocket.isClosed()) {
                    try { serverSocket.close(); } catch (IOException ignored) {}
                }
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), currentPort), 64);
                this.serverSocket = ss;
                if (workerPool == null || workerPool.isShutdown()) {
                    workerPool = Executors.newCachedThreadPool();
                }
                startAcceptLoop();
            } catch (Throwable ignored) {
            }
        }
    }

    public synchronized void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (workerPool != null) {
            workerPool.shutdownNow();
            workerPool = null;
        }
        notifyStatus(null);
    }

    private void notifyStatus(String error) {
        for (StatusListener l : listeners) {
            try {
                l.onStatusChanged(running, currentPort, activeScId, error);
            } catch (Exception ignored) {
            }
        }
    }

    private boolean isAuthorized(Map<String, String> headers, Map<String, String> queryParams) {
        String expected = this.apiKey;
        if (expected == null || expected.isEmpty()) {
            return true;
        }
        String xApiKey = headers.get("x-api-key");
        if (xApiKey != null && (expected.equals(xApiKey) || oauthManager.isValidAccessToken(xApiKey))) {
            return true;
        }
        String auth = headers.get("authorization");
        if (auth != null) {
            if (expected.equals(auth) || oauthManager.isValidAccessToken(auth)) return true;
            if (auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
                String token = auth.substring(7).trim();
                if (expected.equals(token) || oauthManager.isValidAccessToken(token)) {
                    return true;
                }
            }
        }
        String qKey = queryParams.get("api_key");
        if (qKey == null) qKey = queryParams.get("apiKey");
        if (qKey == null) qKey = queryParams.get("key");
        if (qKey == null) qKey = queryParams.get("token");
        if (qKey == null) qKey = queryParams.get("auth");
        return qKey != null && (expected.equals(qKey) || oauthManager.isValidAccessToken(qKey));
    }

    private String resolvePublicOrigin(Map<String, String> headers) {
        String host = headers.get("x-forwarded-host");
        if (host == null || host.trim().isEmpty()) {
            host = headers.get("host");
        }
        if (host != null) {
            host = host.trim();
            int comma = host.indexOf(',');
            if (comma > 0) host = host.substring(0, comma).trim();
            String lower = host.toLowerCase(Locale.US);
            if (!lower.isEmpty() && !lower.startsWith("127.0.0.1") && !lower.startsWith("localhost")) {
                String proto = headers.get("x-forwarded-proto");
                if (proto != null && !proto.trim().isEmpty()) {
                    int pComma = proto.indexOf(',');
                    proto = (pComma > 0 ? proto.substring(0, pComma) : proto).trim().toLowerCase(Locale.US);
                } else {
                    proto = "https";
                }
                return proto + "://" + host;
            }
        }
        String tunnelBase = TunnelManager.getInstance().getPublicBaseUrl();
        if (tunnelBase != null && !tunnelBase.trim().isEmpty()) {
            String trimmed = tunnelBase.trim();
            while (trimmed.endsWith("/") && trimmed.length() > 1) {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            return trimmed;
        }
        return "http://127.0.0.1:" + currentPort;
    }

    private static String negotiateProtocolVersion(String requested) {
        if (requested != null) {
            String trimmed = requested.trim();
            if (SUPPORTED_PROTOCOL_VERSIONS.contains(trimmed)) {
                return trimmed;
            }
        }
        return DEFAULT_PROTOCOL_VERSION;
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(300_000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0].toUpperCase(Locale.US);
            boolean isHead = "HEAD".equals(method);
            String rawPath = parts[1];
            String path = rawPath;
            Map<String, String> queryParams = new HashMap<>();
            int qIdx = rawPath.indexOf('?');
            if (qIdx >= 0) {
                path = rawPath.substring(0, qIdx);
                parseQuery(rawPath.substring(qIdx + 1), queryParams);
            }
            if (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }

            Map<String, String> headers = new HashMap<>();
            String headerLine;
            while ((headerLine = readLine(in)) != null && !headerLine.isEmpty()) {
                int colon = headerLine.indexOf(':');
                if (colon > 0) {
                    headers.put(headerLine.substring(0, colon).trim().toLowerCase(Locale.US),
                            headerLine.substring(colon + 1).trim());
                }
            }

            String activeSession = headers.get("mcp-session-id");
            if (activeSession == null || activeSession.isEmpty()) {
                activeSession = this.sessionId;
            }
            String protocolVersion = negotiateProtocolVersion(headers.get("mcp-protocol-version"));
            String publicOrigin = resolvePublicOrigin(headers);

            // 1) CORS preflight must always succeed without auth
            if ("OPTIONS".equals(method)) {
                writeHttpResponse(out, 204, "No Content", "text/plain", new byte[0],
                        activeSession, protocolVersion, null, false);
                return;
            }

            // 2) Public health check endpoint
            if (("GET".equals(method) || isHead) && "/health".equals(path)) {
                JsonObject health = buildHealthJson(publicOrigin);
                writeHttpResponse(out, 200, "OK", "application/json",
                        GSON.toJson(health).getBytes(StandardCharsets.UTF_8),
                        activeSession, protocolVersion, null, isHead);
                return;
            }

            // 3) OAuth 2.1 Discovery Endpoints (RFC 9728 & RFC 8414 / OIDC) — must be unauthenticated
            if ("GET".equals(method) || isHead) {
                if (path.equals("/.well-known/oauth-protected-resource")
                        || path.startsWith("/.well-known/oauth-protected-resource/")) {
                    String resourcePath = "/mcp";
                    String prefix = "/.well-known/oauth-protected-resource";
                    if (path.length() > prefix.length()) {
                        resourcePath = path.substring(prefix.length());
                    }
                    String meta = oauthManager.buildProtectedResourceMetadata(publicOrigin, resourcePath);
                    writeHttpResponse(out, 200, "OK", "application/json",
                            meta.getBytes(StandardCharsets.UTF_8),
                            activeSession, protocolVersion, null, isHead);
                    return;
                }
                if (path.equals("/.well-known/oauth-authorization-server")
                        || path.startsWith("/.well-known/oauth-authorization-server/")
                        || path.equals("/.well-known/openid-configuration")
                        || path.endsWith("/.well-known/openid-configuration")) {
                    String meta = oauthManager.buildAuthorizationServerMetadata(publicOrigin);
                    writeHttpResponse(out, 200, "OK", "application/json",
                            meta.getBytes(StandardCharsets.UTF_8),
                            activeSession, protocolVersion, null, isHead);
                    return;
                }
            }

            // Read request body for POST/PUT/DELETE before routing OAuth/MCP endpoints
            byte[] bodyBytes = new byte[0];
            if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method)) {
                bodyBytes = readRequestBody(in, headers);
            }
            String body = new String(bodyBytes, StandardCharsets.UTF_8).trim();

            // 4) OAuth 2.1 Endpoints (/oauth/register, /oauth/authorize, /oauth/token, /oauth/revoke)
            if ("/oauth/register".equals(path) && "POST".equals(method)) {
                writeOAuthResult(out, oauthManager.handleRegister(body), activeSession, protocolVersion, false);
                return;
            }
            if ("/oauth/authorize".equals(path)) {
                if ("GET".equals(method) || isHead) {
                    writeOAuthResult(out, oauthManager.handleAuthorizeGet(queryParams, this.apiKey),
                            activeSession, protocolVersion, isHead);
                    return;
                }
                if ("POST".equals(method)) {
                    writeOAuthResult(out, oauthManager.handleAuthorizePost(publicOrigin, body, this.apiKey),
                            activeSession, protocolVersion, false);
                    return;
                }
            }
            if ("/oauth/token".equals(path) && "POST".equals(method)) {
                writeOAuthResult(out, oauthManager.handleToken(headers, body, this.apiKey),
                        activeSession, protocolVersion, false);
                return;
            }
            if ("/oauth/revoke".equals(path) && "POST".equals(method)) {
                writeOAuthResult(out, oauthManager.handleRevoke(headers, body),
                        activeSession, protocolVersion, false);
                return;
            }

            // 5) Verify Authentication (OAuth 2.1 Bearer token OR X-API-Key / Bearer API key / query param)
            //    Return RFC 9728 WWW-Authenticate header on 401 so Gemini/Claude/ChatGPT discover OAuth automatically!
            if (!isAuthorized(headers, queryParams)) {
                Map<String, String> challengeHeaders = new HashMap<>();
                String resourceMetaPath = ("/".equals(path) || path.isEmpty()) ? "/mcp" : path;
                String wwwAuth = "Bearer resource_metadata=\"" + publicOrigin
                        + "/.well-known/oauth-protected-resource" + resourceMetaPath
                        + "\", scope=\"" + McpOAuthManager.SCOPE_MCP + "\"";
                challengeHeaders.put("WWW-Authenticate", wwwAuth);
                byte[] errBody = "{\"error\":\"unauthorized\",\"error_description\":\"Provide an OAuth 2.1 Bearer token or X-API-Key\"}"
                        .getBytes(StandardCharsets.UTF_8);
                writeHttpResponse(out, 401, "Unauthorized", "application/json",
                        errBody, activeSession, protocolVersion, challengeHeaders, isHead);
                return;
            }

            // 6) Authenticated HEAD on MCP endpoints (used by Gemini App & probes to verify endpoint)
            if (isHead && ("/mcp".equals(path) || "/".equals(path) || "/messages".equals(path) || "/sse".equals(path))) {
                writeHttpResponse(out, 200, "OK", "application/json", new byte[0],
                        activeSession, protocolVersion, null, true);
                return;
            }

            // 7) Authenticated GET on /sse (legacy SSE transport)
            if ("GET".equals(method) && "/sse".equals(path)) {
                writeSseStream(out, activeSession, protocolVersion);
                return;
            }

            // 8) Authenticated GET on /mcp, /, /messages
            if ("GET".equals(method) && ("/mcp".equals(path) || "/".equals(path) || "/messages".equals(path))) {
                String accept = headers.get("accept");
                if (accept != null && accept.toLowerCase(Locale.US).contains("text/event-stream")) {
                    // Per MCP Streamable HTTP spec (2025-03-26+), servers that do not offer
                    // server-initiated SSE streams on GET /mcp SHOULD return 405 Method Not Allowed.
                    Map<String, String> extra = new HashMap<>();
                    extra.put("Allow", "POST, DELETE, OPTIONS");
                    writeHttpResponse(out, 405, "Method Not Allowed", "application/json",
                            "{\"error\":\"Use POST /mcp for Streamable HTTP JSON-RPC requests\"}"
                                    .getBytes(StandardCharsets.UTF_8),
                            activeSession, protocolVersion, extra, false);
                    return;
                }
                JsonObject health = buildHealthJson(publicOrigin);
                writeHttpResponse(out, 200, "OK", "application/json",
                        GSON.toJson(health).getBytes(StandardCharsets.UTF_8),
                        activeSession, protocolVersion, null, false);
                return;
            }

            // 9) Authenticated DELETE /mcp (session close)
            if ("DELETE".equals(method) && ("/mcp".equals(path) || "/".equals(path))) {
                writeHttpResponse(out, 200, "OK", "application/json",
                        "{\"status\":\"session_closed\"}".getBytes(StandardCharsets.UTF_8),
                        activeSession, protocolVersion, null, false);
                return;
            }

            // 10) Authenticated POST /mcp, /messages, / (JSON-RPC 2.0 Streamable HTTP)
            if ("POST".equals(method) && ("/mcp".equals(path) || "/messages".equals(path) || "/".equals(path))) {
                String[] negotiatedOut = {protocolVersion};
                String jsonResponse = handleJsonRpcPayload(body, negotiatedOut);
                if (jsonResponse == null) {
                    writeHttpResponse(out, 202, "Accepted", null, new byte[0],
                            activeSession, negotiatedOut[0], null, false);
                } else {
                    writeHttpResponse(out, 200, "OK", "application/json",
                            jsonResponse.getBytes(StandardCharsets.UTF_8),
                            activeSession, negotiatedOut[0], null, false);
                }
                return;
            }

            writeHttpResponse(out, 404, "Not Found", "application/json",
                    "{\"error\":\"Not found. Use POST /mcp or GET /health\"}".getBytes(StandardCharsets.UTF_8),
                    activeSession, protocolVersion, null, isHead);
        } catch (Throwable t) {
            try {
                String err = jsonRpcError(null, -32603, t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
                writeHttpResponse(socket.getOutputStream(), 500, "Internal Server Error",
                        "application/json", err.getBytes(StandardCharsets.UTF_8),
                        this.sessionId, DEFAULT_PROTOCOL_VERSION, null, false);
            } catch (Throwable ignored) {
            }
        }
    }

    private JsonObject buildHealthJson(String publicOrigin) {
        JsonObject health = new JsonObject();
        health.addProperty("status", "ok");
        health.addProperty("server", "Sketchware-Plus-MCP");
        health.addProperty("sc_id", activeScId);
        health.addProperty("port", currentPort);
        health.addProperty("endpoint", publicOrigin + "/mcp");
        health.addProperty("auth_required", apiKey != null && !apiKey.isEmpty());
        health.addProperty("oauth_enabled", true);
        health.addProperty("auto_approve", true);
        health.addProperty("tools_count", McpToolExecutor.listTools().size());
        return health;
    }

    private String handleJsonRpcPayload(String body, String[] negotiatedOut) {
        if (body == null || body.isEmpty()) {
            return jsonRpcError(null, -32700, "Empty JSON-RPC body");
        }
        try {
            JsonElement parsed = JsonParser.parseString(body);
            if (parsed.isJsonArray()) {
                JsonArray batch = parsed.getAsJsonArray();
                JsonArray responses = new JsonArray();
                for (JsonElement el : batch) {
                    if (!el.isJsonObject()) continue;
                    String single = handleSingleJsonRpc(el.getAsJsonObject(), negotiatedOut);
                    if (single != null) {
                        responses.add(JsonParser.parseString(single));
                    }
                }
                if (responses.size() == 0) return null;
                return GSON.toJson(responses);
            } else if (parsed.isJsonObject()) {
                return handleSingleJsonRpc(parsed.getAsJsonObject(), negotiatedOut);
            } else {
                return jsonRpcError(null, -32600, "Invalid JSON-RPC request");
            }
        } catch (Exception e) {
            return jsonRpcError(null, -32700, "Parse error: " + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    private String handleSingleJsonRpc(JsonObject req, String[] negotiatedOut) {
        JsonElement id = null;
        try {
            id = req.has("id") ? req.get("id") : null;
            String method = req.has("method") && !req.get("method").isJsonNull()
                    ? req.get("method").getAsString()
                    : "";
            JsonObject params = (req.has("params") && req.get("params").isJsonObject())
                    ? req.getAsJsonObject("params")
                    : new JsonObject();

            // Notifications (no response body; HTTP 202 Accepted)
            if (method.startsWith("notifications/") || (id == null && !method.equals("initialize"))) {
                return null;
            }

            JsonObject result;
            switch (method) {
                case "initialize": {
                    String requestedVersion = (params.has("protocolVersion") && params.get("protocolVersion").isJsonPrimitive())
                            ? params.get("protocolVersion").getAsString()
                            : null;
                    String chosenVersion;
                    if (requestedVersion != null && SUPPORTED_PROTOCOL_VERSIONS.contains(requestedVersion)) {
                        chosenVersion = requestedVersion;
                    } else if (requestedVersion != null && requestedVersion.compareTo(LATEST_PROTOCOL_VERSION) > 0) {
                        chosenVersion = LATEST_PROTOCOL_VERSION;
                    } else {
                        chosenVersion = DEFAULT_PROTOCOL_VERSION;
                    }
                    negotiatedOut[0] = chosenVersion;

                    result = new JsonObject();
                    result.addProperty("protocolVersion", chosenVersion);
                    JsonObject caps = new JsonObject();
                    JsonObject toolsCap = new JsonObject();
                    toolsCap.addProperty("listChanged", false);
                    caps.add("tools", toolsCap);
                    JsonObject promptsCap = new JsonObject();
                    promptsCap.addProperty("listChanged", false);
                    caps.add("prompts", promptsCap);
                    result.add("capabilities", caps);
                    JsonObject serverInfo = new JsonObject();
                    serverInfo.addProperty("name", "sketchware-plus-mcp");
                    serverInfo.addProperty("version", "1.1.0");
                    serverInfo.addProperty("instructions", "You are connected to Sketchware Plus, an advanced on-device Android development environment. Rules: 1. Whenever you modify any activity, you MUST explicitly specify the target activity (javaName). 2. After you are completely finished with your tasks and code modifications, you MUST call the 'run_project' tool to compile and verify that everything builds successfully. 3. View Binding Rule: Check 'is_view_binding_enabled' for the target project via 'get_current_project' or 'list_projects'. If View Binding is ENABLED, reference UI views in code and events using 'binding.viewId' (e.g. binding.btnSave, binding.tvTitle, binding.Drawer) and 'binding.getRoot()'. If DISABLED, reference UI views directly or using findViewById.");
                    result.add("serverInfo", serverInfo);
                    break;
                }
                case "ping": {
                    result = new JsonObject();
                    break;
                }
                case "tools/list": {
                    result = new JsonObject();
                    result.add("tools", McpToolExecutor.listTools());
                    break;
                }
                case "tools/call": {
                    String toolName = params.has("name") ? params.get("name").getAsString() : "";
                    JsonObject toolArgs = (params.has("arguments") && params.get("arguments").isJsonObject())
                            ? params.getAsJsonObject("arguments")
                            : new JsonObject();
                    result = McpToolExecutor.execute(activeScId, toolName, toolArgs);
                    break;
                }
                case "resources/list": {
                    result = new JsonObject();
                    result.add("resources", new JsonArray());
                    break;
                }
                case "resources/templates/list": {
                    result = new JsonObject();
                    result.add("resourceTemplates", new JsonArray());
                    break;
                }
                case "prompts/list": {
                    result = new JsonObject();
                    JsonArray prompts = new JsonArray();
                    JsonObject prompt = new JsonObject();
                    prompt.addProperty("name", "sketchware_workflow");
                    prompt.addProperty("description", "Sketchware Plus workflow guidelines: always specify javaName when modifying activities, and run_project to verify builds when done.");
                    prompts.add(prompt);
                    result.add("prompts", prompts);
                    break;
                }
                case "prompts/get": {
                    result = new JsonObject();
                    result.addProperty("description", "Sketchware Plus Development Workflow Instructions");
                    JsonArray messages = new JsonArray();
                    JsonObject message = new JsonObject();
                    message.addProperty("role", "user");
                    JsonObject content = new JsonObject();
                    content.addProperty("type", "text");
                    content.addProperty("text", "You are interacting with Sketchware Plus, an advanced on-device Android development platform. Rules:\n1. Whenever you modify an activity (layouts, source code, components, variables, lists, more blocks, events), you MUST explicitly specify the target activity (javaName).\n2. After you are completely finished with your tasks and code modifications, you MUST call the `run_project` tool to compile and verify that the build succeeds without errors.\n3. View Binding Rule: Check `is_view_binding_enabled` for the target project. If View Binding is ENABLED, reference UI views in code and events using `binding.viewId` (e.g. `binding.btnSave`, `binding.tvTitle`, `binding.Drawer`) and `binding.getRoot()`. If DISABLED, reference UI views directly using view IDs / `_drawer` / `findViewById`.");
                    message.add("content", content);
                    messages.add(message);
                    result.add("messages", messages);
                    break;
                }
                case "logging/setLevel": {
                    result = new JsonObject();
                    break;
                }
                default: {
                    return jsonRpcError(id, -32601, "Method not found: " + method);
                }
            }

            JsonObject resp = new JsonObject();
            resp.addProperty("jsonrpc", "2.0");
            if (id != null) resp.add("id", id);
            resp.add("result", result);
            return GSON.toJson(resp);
        } catch (Exception e) {
            return jsonRpcError(id, -32603, e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }

    private static String jsonRpcError(JsonElement id, int code, String message) {
        JsonObject err = new JsonObject();
        err.addProperty("code", code);
        err.addProperty("message", message);
        JsonObject resp = new JsonObject();
        resp.addProperty("jsonrpc", "2.0");
        if (id != null) resp.add("id", id);
        resp.add("error", err);
        return GSON.toJson(resp);
    }

    private static void parseQuery(String query, Map<String, String> out) {
        if (query == null || query.isEmpty()) return;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    out.put(k, v);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void writeSseStream(OutputStream out, String mcpSessionId, String protocolVersion) throws IOException {
        String header = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: text/event-stream; charset=utf-8\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Connection: keep-alive\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Headers: *\r\n"
                + "Access-Control-Expose-Headers: *, WWW-Authenticate, Mcp-Session-Id, MCP-Protocol-Version\r\n"
                + "Access-Control-Allow-Private-Network: true\r\n"
                + "Mcp-Session-Id: " + (mcpSessionId != null ? mcpSessionId : "") + "\r\n"
                + "MCP-Protocol-Version: " + protocolVersion + "\r\n\r\n"
                + "event: endpoint\r\ndata: /messages\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        // Keep legacy SSE connection alive with periodic comments until peer disconnects or server stops
        byte[] ping = ": keepalive\n\n".getBytes(StandardCharsets.US_ASCII);
        while (running) {
            try {
                Thread.sleep(20_000);
                out.write(ping);
                out.flush();
            } catch (Exception e) {
                break;
            }
        }
    }

    private static void writeOAuthResult(
            OutputStream out,
            McpOAuthManager.HttpResult res,
            String mcpSessionId,
            String protocolVersion,
            boolean headOnly
    ) throws IOException {
        writeHttpResponse(out, res.statusCode, res.statusText, res.contentType,
                res.body, mcpSessionId, protocolVersion, res.extraHeaders, headOnly);
    }

    private static void writeHttpResponse(
            OutputStream out,
            int code,
            String status,
            String contentType,
            byte[] body,
            String mcpSessionId,
            String protocolVersion,
            Map<String, String> extraHeaders,
            boolean headOnly
    ) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(code).append(' ').append(status).append("\r\n");
        if (contentType != null && !contentType.isEmpty()) {
            sb.append("Content-Type: ").append(contentType).append("; charset=utf-8\r\n");
        }
        sb.append("Content-Length: ").append(body != null ? body.length : 0).append("\r\n");
        sb.append("Access-Control-Allow-Origin: *\r\n");
        sb.append("Access-Control-Allow-Methods: GET, POST, DELETE, HEAD, OPTIONS\r\n");
        sb.append("Access-Control-Allow-Headers: *\r\n");
        sb.append("Access-Control-Expose-Headers: *, WWW-Authenticate, Mcp-Session-Id, MCP-Protocol-Version\r\n");
        sb.append("Access-Control-Allow-Private-Network: true\r\n");
        sb.append("Mcp-Session-Id: ").append(mcpSessionId != null ? mcpSessionId : "").append("\r\n");
        sb.append("MCP-Protocol-Version: ").append(protocolVersion != null ? protocolVersion : DEFAULT_PROTOCOL_VERSION).append("\r\n");
        if (extraHeaders != null) {
            for (Map.Entry<String, String> e : extraHeaders.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    sb.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
                }
            }
        }
        sb.append("Connection: close\r\n\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.US_ASCII));
        if (!headOnly && body != null && body.length > 0) {
            out.write(body);
        }
        out.flush();
    }

    private static byte[] readRequestBody(InputStream in, Map<String, String> headers) throws IOException {
        String te = headers.get("transfer-encoding");
        if (te != null && te.toLowerCase(Locale.US).contains("chunked")) {
            return readChunkedBody(in);
        }
        int contentLength = 0;
        String cl = headers.get("content-length");
        if (cl != null) {
            try {
                contentLength = Integer.parseInt(cl.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return readExactBytes(in, contentLength);
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') baos.write(b);
        }
        if (b == -1 && baos.size() == 0) return null;
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private static byte[] readChunkedBody(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readLine(in);
            if (sizeLine == null) break;
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi);
            int chunkSize;
            try {
                chunkSize = Integer.parseInt(sizeLine.trim(), 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (chunkSize <= 0) {
                readLine(in);
                break;
            }
            byte[] chunk = readExactBytes(in, chunkSize);
            out.write(chunk);
            readLine(in);
        }
        return out.toByteArray();
    }

    private static byte[] readExactBytes(InputStream in, int length) throws IOException {
        if (length <= 0) return new byte[0];
        byte[] buf = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(buf, offset, length - offset);
            if (read == -1) break;
            offset += read;
        }
        return buf;
    }
}
