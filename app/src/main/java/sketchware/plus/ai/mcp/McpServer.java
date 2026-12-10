package sketchware.plus.ai.mcp;

import com.google.gson.Gson;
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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Embedded localhost MCP (Model Context Protocol) JSON-RPC 2.0 server.
 * Supports:
 *  - Streamable HTTP (POST/DELETE /mcp), POST /messages, GET /health, GET /mcp
 *  - Authentication via X-API-Key, Authorization: Bearer <key>, or ?api_key=<key>
 *  - Full Browser CORS (Access-Control-Allow-Origin: *, Access-Control-Allow-Headers: *,
 *    Access-Control-Allow-Private-Network: true)
 */
public final class McpServer {

    public interface StatusListener {
        void onStatusChanged(boolean running, int port, String scId, String error);
    }

    public static final int DEFAULT_PORT = 8765;
    private static final Gson GSON = new Gson();
    private static final McpServer INSTANCE = new McpServer();

    private final CopyOnWriteArrayList<StatusListener> listeners = new CopyOnWriteArrayList<>();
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
        if (expected.equals(xApiKey)) {
            return true;
        }
        String auth = headers.get("authorization");
        if (auth != null) {
            if (auth.equals(expected)) return true;
            if (auth.regionMatches(true, 0, "Bearer ", 0, 7)
                    && expected.equals(auth.substring(7).trim())) {
                return true;
            }
        }
        String qKey = queryParams.get("api_key");
        if (qKey == null) qKey = queryParams.get("apiKey");
        if (qKey == null) qKey = queryParams.get("key");
        if (qKey == null) qKey = queryParams.get("token");
        if (qKey == null) qKey = queryParams.get("auth");
        return expected.equals(qKey);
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

            // CORS preflight must always succeed without auth
            if ("OPTIONS".equals(method)) {
                writeHttpResponse(out, 204, "No Content", "text/plain", new byte[0], activeSession);
                return;
            }

            if ("GET".equals(method) && ("/health".equals(path) || "/".equals(path) || "/mcp".equals(path) || "/sse".equals(path) || "/messages".equals(path))) {
                String accept = headers.get("accept");
                if (accept != null && accept.contains("text/event-stream")) {
                    writeSsePing(out, activeSession);
                    return;
                }
                JsonObject health = new JsonObject();
                health.addProperty("status", "ok");
                health.addProperty("server", "Sketchware-Plus-MCP");
                health.addProperty("sc_id", activeScId);
                health.addProperty("port", currentPort);
                health.addProperty("endpoint", getEndpointUrl());
                health.addProperty("auth_required", apiKey != null && !apiKey.isEmpty());
                health.addProperty("auto_approve", true);
                health.addProperty("tools_count", McpToolExecutor.listTools().size());
                writeHttpResponse(out, 200, "OK", "application/json",
                        GSON.toJson(health).getBytes(StandardCharsets.UTF_8), activeSession);
                return;
            }

            // Verify X-API-Key / Bearer authentication for all MCP endpoints
            if (!isAuthorized(headers, queryParams)) {
                writeHttpResponse(out, 401, "Unauthorized", "application/json",
                        "{\"error\":\"Unauthorized: provide valid X-API-Key or Authorization: Bearer token\"}"
                                .getBytes(StandardCharsets.UTF_8), activeSession);
                return;
            }

            if ("DELETE".equals(method) && "/mcp".equals(path)) {
                writeHttpResponse(out, 200, "OK", "application/json",
                        "{\"status\":\"session_closed\"}".getBytes(StandardCharsets.UTF_8), activeSession);
                return;
            }

            byte[] bodyBytes;
            String te = headers.get("transfer-encoding");
            if (te != null && te.toLowerCase(Locale.US).contains("chunked")) {
                bodyBytes = readChunkedBody(in);
            } else {
                int contentLength = 0;
                String cl = headers.get("content-length");
                if (cl != null) {
                    try {
                        contentLength = Integer.parseInt(cl);
                    } catch (NumberFormatException ignored) {
                    }
                }
                bodyBytes = readExactBytes(in, contentLength);
            }
            String body = new String(bodyBytes, StandardCharsets.UTF_8).trim();

            if ("POST".equals(method) && ("/mcp".equals(path) || "/messages".equals(path) || "/".equals(path))) {
                String jsonResponse = handleJsonRpc(body);
                if (jsonResponse == null) {
                    writeHttpResponse(out, 202, "Accepted", "application/json", new byte[0], activeSession);
                } else {
                    writeHttpResponse(out, 200, "OK", "application/json",
                            jsonResponse.getBytes(StandardCharsets.UTF_8), activeSession);
                }
                return;
            }

            writeHttpResponse(out, 404, "Not Found", "application/json",
                    "{\"error\":\"Not found. Use POST /mcp or GET /health\"}".getBytes(StandardCharsets.UTF_8),
                    activeSession);
        } catch (Throwable t) {
            try {
                String err = jsonRpcError(null, -32603, t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
                writeHttpResponse(socket.getOutputStream(), 500, "Internal Server Error",
                        "application/json", err.getBytes(StandardCharsets.UTF_8), this.sessionId);
            } catch (Throwable ignored) {
            }
        }
    }

    private String handleJsonRpc(String body) {
        JsonElement id = null;
        try {
            JsonObject req = JsonParser.parseString(body).getAsJsonObject();
            id = req.has("id") ? req.get("id") : null;
            String method = req.has("method") ? req.get("method").getAsString() : "";
            JsonObject params = (req.has("params") && req.get("params").isJsonObject())
                    ? req.getAsJsonObject("params")
                    : new JsonObject();

            if (method.startsWith("notifications/")) {
                return null;
            }

            JsonObject result;
            switch (method) {
                case "initialize": {
                    result = new JsonObject();
                    result.addProperty("protocolVersion", "2024-11-05");
                    JsonObject caps = new JsonObject();
                    caps.add("tools", new JsonObject());
                    result.add("capabilities", caps);
                    JsonObject serverInfo = new JsonObject();
                    serverInfo.addProperty("name", "sketchware-plus-mcp");
                    serverInfo.addProperty("version", "1.0.0");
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

    private static void writeSsePing(OutputStream out, String mcpSessionId) throws IOException {
        String header = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: text/event-stream; charset=utf-8\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Connection: keep-alive\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Headers: *\r\n"
                + "Access-Control-Expose-Headers: *\r\n"
                + "Access-Control-Allow-Private-Network: true\r\n"
                + "Mcp-Session-Id: " + (mcpSessionId != null ? mcpSessionId : "") + "\r\n"
                + "MCP-Protocol-Version: 2024-11-05\r\n\r\n"
                + "event: endpoint\r\ndata: /mcp\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static void writeHttpResponse(
            OutputStream out,
            int code,
            String status,
            String contentType,
            byte[] body,
            String mcpSessionId
    ) throws IOException {
        String header = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "; charset=utf-8\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n"
                + "Access-Control-Allow-Headers: *\r\n"
                + "Access-Control-Expose-Headers: *\r\n"
                + "Access-Control-Allow-Private-Network: true\r\n"
                + "Mcp-Session-Id: " + (mcpSessionId != null ? mcpSessionId : "") + "\r\n"
                + "MCP-Protocol-Version: 2024-11-05\r\n"
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        if (body.length > 0) out.write(body);
        out.flush();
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
