package sketchware.plus.ai.mcp;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Embedded OAuth 2.1 Authorization Server for Sketchware Plus MCP.
 * Enables seamless Remote MCP connection from:
 *  - Google Gemini Web & Mobile App (Connected Apps / Custom apps / Developer Mode)
 *  - Google Gemini Enterprise & Gemini CLI
 *  - Claude Web / Claude Desktop / ChatGPT / Cursor / Windsurf
 * <p>
 * Implements:
 *  - RFC 9728 Protected Resource Metadata (/.well-known/oauth-protected-resource[/mcp])
 *  - RFC 8414 Authorization Server Metadata (/.well-known/oauth-authorization-server)
 *  - RFC 7591 Dynamic Client Registration (POST /oauth/register)
 *  - RFC 7636 PKCE S256 (GET/POST /oauth/authorize + POST /oauth/token)
 *  - RFC 9207 Authorization Server Issuer Identification (iss parameter)
 *  - RFC 7009 Token Revocation (POST /oauth/revoke)
 *  - Non-rotating refresh tokens for Google Connected Apps compatibility
 */
public final class McpOAuthManager {

    public static final String STATIC_CLIENT_ID = "sketchware-plus";
    public static final String SCOPE_MCP = "mcp";
    public static final String SCOPE_GEMINI_COMPAT = "ACCESS_VIEW_MANAGE_MCP_CONTENT";

    private static final String PREFS_OAUTH = "sketchware_mcp_oauth";
    private static final String KEY_STATE_JSON = "oauth_state_v1";
    private static final long AUTH_CODE_TTL_MS = 5L * 60L * 1000L; // 5 minutes
    private static final long ACCESS_TOKEN_TTL_SEC = 3600L; // 1 hour
    private static final long ACCESS_TOKEN_TTL_MS = ACCESS_TOKEN_TTL_SEC * 1000L;
    private static final long REFRESH_TOKEN_TTL_MS = 180L * 24L * 60L * 60L * 1000L; // 180 days
    private static final int MAX_REDIRECT_URIS = 32;
    private static final int MAX_CLIENTS = 64;
    private static final int MAX_TOKENS = 64;

    private static final Gson GSON = new Gson();
    private static final SecureRandom RANDOM = new SecureRandom();

    public static final class HttpResult {
        public final int statusCode;
        public final String statusText;
        public final String contentType;
        public final byte[] body;
        public final Map<String, String> extraHeaders;

        public HttpResult(int statusCode, String statusText, String contentType, String body) {
            this(statusCode, statusText, contentType, body != null ? body.getBytes(StandardCharsets.UTF_8) : new byte[0], null);
        }

        public HttpResult(int statusCode, String statusText, String contentType, byte[] body, Map<String, String> extraHeaders) {
            this.statusCode = statusCode;
            this.statusText = statusText;
            this.contentType = contentType;
            this.body = body != null ? body : new byte[0];
            this.extraHeaders = extraHeaders;
        }
    }

    private static final class RegisteredClient {
        String clientId;
        String clientSecret; // empty for public ("none") clients
        String clientName;
        String tokenEndpointAuthMethod;
        List<String> redirectUris = new ArrayList<>();
        long issuedAtSec;
    }

    private static final class AuthCodeRecord {
        String code;
        String clientId;
        String redirectUri;
        String codeChallenge;
        String codeChallengeMethod;
        String scope;
        String resource;
        long expiresAtMs;
    }

    private static final class TokenRecord {
        String accessToken;
        String refreshToken;
        String clientId;
        String scope;
        String resource;
        long accessExpiresAtMs;
        long refreshExpiresAtMs;
    }

    private final ConcurrentHashMap<String, RegisteredClient> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AuthCodeRecord> authCodes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TokenRecord> tokensByAccess = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TokenRecord> tokensByRefresh = new ConcurrentHashMap<>();

    private volatile Context appContext;
    private volatile boolean loaded;

    public synchronized void init(Context context) {
        if (context == null) return;
        this.appContext = context.getApplicationContext();
        if (!loaded) {
            loaded = true;
            loadPersistedState();
        }
    }

    public synchronized void revokeAllTokens() {
        authCodes.clear();
        tokensByAccess.clear();
        tokensByRefresh.clear();
        persistState();
    }

    public boolean isValidAccessToken(String token) {
        if (token == null || token.isEmpty()) return false;
        TokenRecord rec = tokensByAccess.get(token);
        if (rec == null) return false;
        long now = System.currentTimeMillis();
        if (rec.accessExpiresAtMs <= now) {
            tokensByAccess.remove(token);
            return false;
        }
        return true;
    }

    public String buildProtectedResourceMetadata(String origin, String resourcePath) {
        String cleanOrigin = stripTrailingSlash(origin);
        String cleanPath = (resourcePath == null || resourcePath.isEmpty()) ? "/mcp" : resourcePath;
        if (!cleanPath.startsWith("/")) cleanPath = "/" + cleanPath;

        JsonObject doc = new JsonObject();
        doc.addProperty("resource", cleanOrigin + cleanPath);

        JsonArray authServers = new JsonArray();
        authServers.add(cleanOrigin);
        doc.add("authorization_servers", authServers);

        JsonArray scopes = new JsonArray();
        scopes.add(SCOPE_MCP);
        scopes.add(SCOPE_GEMINI_COMPAT);
        doc.add("scopes_supported", scopes);

        JsonArray bearerMethods = new JsonArray();
        bearerMethods.add("header");
        doc.add("bearer_methods_supported", bearerMethods);

        doc.addProperty("resource_name", "Sketchware Plus");
        return GSON.toJson(doc);
    }

    public String buildAuthorizationServerMetadata(String origin) {
        String cleanOrigin = stripTrailingSlash(origin);

        JsonObject doc = new JsonObject();
        doc.addProperty("issuer", cleanOrigin);
        doc.addProperty("authorization_endpoint", cleanOrigin + "/oauth/authorize");
        doc.addProperty("token_endpoint", cleanOrigin + "/oauth/token");
        doc.addProperty("registration_endpoint", cleanOrigin + "/oauth/register");
        doc.addProperty("revocation_endpoint", cleanOrigin + "/oauth/revoke");

        JsonArray responseTypes = new JsonArray();
        responseTypes.add("code");
        doc.add("response_types_supported", responseTypes);

        JsonArray grantTypes = new JsonArray();
        grantTypes.add("authorization_code");
        grantTypes.add("refresh_token");
        doc.add("grant_types_supported", grantTypes);

        JsonArray authMethods = new JsonArray();
        authMethods.add("none");
        authMethods.add("client_secret_post");
        authMethods.add("client_secret_basic");
        doc.add("token_endpoint_auth_methods_supported", authMethods);

        JsonArray pkceMethods = new JsonArray();
        pkceMethods.add("S256");
        doc.add("code_challenge_methods_supported", pkceMethods);

        JsonArray scopes = new JsonArray();
        scopes.add(SCOPE_MCP);
        scopes.add(SCOPE_GEMINI_COMPAT);
        doc.add("scopes_supported", scopes);

        doc.addProperty("authorization_response_iss_parameter_supported", true);
        doc.addProperty("client_id_metadata_document_supported", false);
        doc.addProperty("service_documentation", cleanOrigin + "/health");
        return GSON.toJson(doc);
    }

    public HttpResult handleRegister(String body) {
        try {
            JsonObject req = (body != null && !body.trim().isEmpty())
                    ? JsonParser.parseString(body).getAsJsonObject()
                    : new JsonObject();

            List<String> redirectUris = new ArrayList<>();
            if (req.has("redirect_uris") && req.get("redirect_uris").isJsonArray()) {
                JsonArray arr = req.getAsJsonArray("redirect_uris");
                if (arr.size() == 0 || arr.size() > MAX_REDIRECT_URIS) {
                    return oauthError(400, "invalid_redirect_uri",
                            "redirect_uris must contain between 1 and " + MAX_REDIRECT_URIS + " valid URIs.");
                }
                for (JsonElement el : arr) {
                    if (!el.isJsonPrimitive()) continue;
                    String uri = el.getAsString().trim();
                    if (!isAllowedRedirectUri(uri)) {
                        return oauthError(400, "invalid_redirect_uri", "Unsupported redirect_uri: " + uri);
                    }
                    if (!redirectUris.contains(uri)) {
                        redirectUris.add(uri);
                    }
                }
            }
            if (redirectUris.isEmpty()) {
                return oauthError(400, "invalid_redirect_uri", "At least one valid redirect_uri is required.");
            }

            String clientName = req.has("client_name") && !req.get("client_name").isJsonNull()
                    ? req.get("client_name").getAsString().trim()
                    : inferClientNameFromRedirects(redirectUris);
            if (clientName.isEmpty()) clientName = "MCP Client";

            String requestedAuthMethod = req.has("token_endpoint_auth_method") && !req.get("token_endpoint_auth_method").isJsonNull()
                    ? req.get("token_endpoint_auth_method").getAsString().trim()
                    : "client_secret_post";
            if (!"none".equals(requestedAuthMethod)
                    && !"client_secret_post".equals(requestedAuthMethod)
                    && !"client_secret_basic".equals(requestedAuthMethod)) {
                requestedAuthMethod = "client_secret_post";
            }

            RegisteredClient client = new RegisteredClient();
            client.clientId = "swp_cid_" + randomBase64Url(18);
            client.clientSecret = "none".equals(requestedAuthMethod) ? "" : ("swp_csec_" + randomBase64Url(24));
            client.clientName = clientName;
            client.tokenEndpointAuthMethod = requestedAuthMethod;
            client.redirectUris = redirectUris;
            client.issuedAtSec = System.currentTimeMillis() / 1000L;

            pruneExcessClients();
            clients.put(client.clientId, client);
            persistState();

            JsonObject resp = new JsonObject();
            resp.addProperty("client_id", client.clientId);
            if (!client.clientSecret.isEmpty()) {
                resp.addProperty("client_secret", client.clientSecret);
                resp.addProperty("client_secret_expires_at", 0);
            }
            resp.addProperty("client_id_issued_at", client.issuedAtSec);
            resp.addProperty("client_name", client.clientName);
            resp.addProperty("token_endpoint_auth_method", client.tokenEndpointAuthMethod);

            JsonArray urisJson = new JsonArray();
            for (String u : client.redirectUris) urisJson.add(u);
            resp.add("redirect_uris", urisJson);

            JsonArray grantTypes = new JsonArray();
            grantTypes.add("authorization_code");
            grantTypes.add("refresh_token");
            resp.add("grant_types", grantTypes);

            JsonArray responseTypes = new JsonArray();
            responseTypes.add("code");
            resp.add("response_types", responseTypes);

            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-store");
            headers.put("Pragma", "no-cache");
            return new HttpResult(201, "Created", "application/json",
                    GSON.toJson(resp).getBytes(StandardCharsets.UTF_8), headers);
        } catch (Exception e) {
            return oauthError(400, "invalid_client_metadata",
                    e.getMessage() != null ? e.getMessage() : "Invalid registration payload");
        }
    }

    public HttpResult handleAuthorizeGet(Map<String, String> queryParams, String masterApiKey) {
        String responseType = safe(queryParams.get("response_type"));
        String clientId = safe(queryParams.get("client_id"));
        String redirectUri = safe(queryParams.get("redirect_uri"));
        String state = safe(queryParams.get("state"));
        String scope = normalizeScope(queryParams.get("scope"));
        String codeChallenge = safe(queryParams.get("code_challenge"));
        String codeChallengeMethod = safe(queryParams.get("code_challenge_method"));
        String resource = safe(queryParams.get("resource"));

        if (!"code".equals(responseType)) {
            return renderErrorPage("Unsupported OAuth response_type. Expected 'code'.");
        }
        if (clientId.isEmpty() || redirectUri.isEmpty()) {
            return renderErrorPage("Missing required client_id or redirect_uri parameter.");
        }
        String validationErr = validateClientAndRedirect(clientId, redirectUri);
        if (validationErr != null) {
            return renderErrorPage(validationErr);
        }
        if (!codeChallenge.isEmpty() && !codeChallengeMethod.isEmpty() && !"S256".equalsIgnoreCase(codeChallengeMethod)) {
            return renderErrorPage("Only PKCE S256 code_challenge_method is supported.");
        }

        String displayName = resolveClientDisplayName(clientId, redirectUri);
        boolean requireToken = masterApiKey != null && !masterApiKey.isEmpty();
        return renderConsentPage(displayName, clientId, redirectUri, state, scope,
                codeChallenge, codeChallengeMethod, resource, requireToken, null);
    }

    public HttpResult handleAuthorizePost(String origin, String body, String masterApiKey) {
        Map<String, String> form = parseFormUrlEncoded(body);
        String decision = safe(form.get("decision"));
        String clientId = safe(form.get("client_id"));
        String redirectUri = safe(form.get("redirect_uri"));
        String state = safe(form.get("state"));
        String scope = normalizeScope(form.get("scope"));
        String codeChallenge = safe(form.get("code_challenge"));
        String codeChallengeMethod = safe(form.get("code_challenge_method"));
        String resource = safe(form.get("resource"));
        String providedToken = safe(form.get("access_token"));

        String validationErr = validateClientAndRedirect(clientId, redirectUri);
        if (validationErr != null) {
            return renderErrorPage(validationErr);
        }

        String issuer = stripTrailingSlash(origin);
        if ("deny".equalsIgnoreCase(decision)) {
            StringBuilder cb = new StringBuilder(redirectUri);
            cb.append(redirectUri.contains("?") ? "&" : "?");
            cb.append("error=access_denied&error_description=User+denied+access");
            if (!state.isEmpty()) cb.append("&state=").append(urlEncode(state));
            cb.append("&iss=").append(urlEncode(issuer));
            return renderRedirectPage(cb.toString());
        }

        boolean requireToken = masterApiKey != null && !masterApiKey.isEmpty();
        if (requireToken && !constantTimeEquals(masterApiKey, providedToken)) {
            String displayName = resolveClientDisplayName(clientId, redirectUri);
            return renderConsentPage(displayName, clientId, redirectUri, state, scope,
                    codeChallenge, codeChallengeMethod, resource, true,
                    "Invalid Access Token. Open Sketchware Plus → AI Remote Bridge → Copy Token and paste it here.");
        }

        purgeExpiredAuthCodes();
        AuthCodeRecord codeRec = new AuthCodeRecord();
        codeRec.code = "swp_ac_" + randomBase64Url(24);
        codeRec.clientId = clientId;
        codeRec.redirectUri = redirectUri;
        codeRec.codeChallenge = codeChallenge;
        codeRec.codeChallengeMethod = codeChallengeMethod.isEmpty() ? "S256" : codeChallengeMethod;
        codeRec.scope = scope;
        codeRec.resource = resource;
        codeRec.expiresAtMs = System.currentTimeMillis() + AUTH_CODE_TTL_MS;
        authCodes.put(codeRec.code, codeRec);

        StringBuilder cb = new StringBuilder(redirectUri);
        cb.append(redirectUri.contains("?") ? "&" : "?");
        cb.append("code=").append(urlEncode(codeRec.code));
        if (!state.isEmpty()) cb.append("&state=").append(urlEncode(state));
        cb.append("&iss=").append(urlEncode(issuer));
        return renderRedirectPage(cb.toString());
    }

    public HttpResult handleToken(Map<String, String> headers, String body, String masterApiKey) {
        Map<String, String> params = parseTokenBody(headers.get("content-type"), body);

        // Extract Basic Auth credentials if provided (client_secret_basic)
        String basicClientId = "";
        String basicClientSecret = "";
        String authHeader = headers.get("authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Basic ", 0, 6)) {
            try {
                byte[] decoded = java.util.Base64.getDecoder().decode(authHeader.substring(6).trim());
                String pair = new String(decoded, StandardCharsets.UTF_8);
                int idx = pair.indexOf(':');
                if (idx >= 0) {
                    basicClientId = urlDecode(pair.substring(0, idx));
                    basicClientSecret = urlDecode(pair.substring(idx + 1));
                }
            } catch (Exception ignored) {
            }
        }

        String grantType = safe(params.get("grant_type"));
        String clientId = safe(params.get("client_id"));
        String clientSecret = safe(params.get("client_secret"));
        if (clientId.isEmpty()) clientId = basicClientId;
        if (clientSecret.isEmpty()) clientSecret = basicClientSecret;

        if ("authorization_code".equals(grantType)) {
            String code = safe(params.get("code"));
            String redirectUri = safe(params.get("redirect_uri"));
            String codeVerifier = safe(params.get("code_verifier"));

            if (code.isEmpty()) {
                return oauthError(400, "invalid_request", "Missing authorization code.");
            }
            AuthCodeRecord rec = authCodes.remove(code);
            if (rec == null || rec.expiresAtMs <= System.currentTimeMillis()) {
                return oauthError(400, "invalid_grant", "Authorization code is invalid or expired.");
            }
            if (!clientId.isEmpty() && !rec.clientId.equals(clientId)) {
                return oauthError(400, "invalid_grant", "client_id mismatch.");
            }
            if (clientId.isEmpty()) {
                clientId = rec.clientId;
            }
            if (!redirectUri.isEmpty() && !rec.redirectUri.equals(redirectUri)) {
                return oauthError(400, "invalid_grant", "redirect_uri mismatch.");
            }
            if (!verifyClientSecretIfRequired(clientId, clientSecret, masterApiKey)) {
                return oauthError(401, "invalid_client", "Invalid client credentials.");
            }
            if (!rec.codeChallenge.isEmpty()) {
                if (codeVerifier.isEmpty() || !verifyPkceS256(codeVerifier, rec.codeChallenge)) {
                    return oauthError(400, "invalid_grant", "Invalid PKCE code_verifier.");
                }
            }

            long now = System.currentTimeMillis();
            TokenRecord tok = new TokenRecord();
            tok.accessToken = "swp_oat_" + randomBase64Url(32);
            tok.refreshToken = "swp_ort_" + randomBase64Url(32);
            tok.clientId = clientId;
            tok.scope = rec.scope;
            tok.resource = rec.resource;
            tok.accessExpiresAtMs = now + ACCESS_TOKEN_TTL_MS;
            tok.refreshExpiresAtMs = now + REFRESH_TOKEN_TTL_MS;

            pruneExcessTokens();
            tokensByAccess.put(tok.accessToken, tok);
            tokensByRefresh.put(tok.refreshToken, tok);
            persistState();

            return buildTokenSuccessResponse(tok);
        }

        if ("refresh_token".equals(grantType)) {
            String refreshToken = safe(params.get("refresh_token"));
            if (refreshToken.isEmpty()) {
                return oauthError(400, "invalid_request", "Missing refresh_token.");
            }
            TokenRecord existing = tokensByRefresh.get(refreshToken);
            long now = System.currentTimeMillis();
            if (existing == null || existing.refreshExpiresAtMs <= now) {
                if (existing != null) tokensByRefresh.remove(refreshToken);
                return oauthError(400, "invalid_grant", "Refresh token is invalid or expired.");
            }
            if (!clientId.isEmpty() && !existing.clientId.equals(clientId)) {
                return oauthError(400, "invalid_grant", "client_id mismatch for refresh token.");
            }
            if (!verifyClientSecretIfRequired(existing.clientId, clientSecret, masterApiKey)) {
                return oauthError(401, "invalid_client", "Invalid client credentials.");
            }

            // Issue fresh access token while keeping the SAME refresh_token stable
            // (required by Google Gemini Connected Apps platform so connectors do not unlink).
            String oldAccess = existing.accessToken;
            existing.accessToken = "swp_oat_" + randomBase64Url(32);
            existing.accessExpiresAtMs = now + ACCESS_TOKEN_TTL_MS;
            existing.refreshExpiresAtMs = now + REFRESH_TOKEN_TTL_MS;
            if (oldAccess != null) tokensByAccess.remove(oldAccess);
            tokensByAccess.put(existing.accessToken, existing);
            persistState();

            return buildTokenSuccessResponse(existing);
        }

        return oauthError(400, "unsupported_grant_type", "Unsupported grant_type: " + grantType);
    }

    public HttpResult handleRevoke(Map<String, String> headers, String body) {
        Map<String, String> params = parseTokenBody(headers.get("content-type"), body);
        String token = safe(params.get("token"));
        if (!token.isEmpty()) {
            TokenRecord byAccess = tokensByAccess.remove(token);
            if (byAccess != null && byAccess.refreshToken != null) {
                tokensByRefresh.remove(byAccess.refreshToken);
            }
            TokenRecord byRefresh = tokensByRefresh.remove(token);
            if (byRefresh != null && byRefresh.accessToken != null) {
                tokensByAccess.remove(byRefresh.accessToken);
            }
            persistState();
        }
        Map<String, String> respHeaders = new HashMap<>();
        respHeaders.put("Cache-Control", "no-store");
        return new HttpResult(200, "OK", "application/json",
                "{\"revoked\":true}".getBytes(StandardCharsets.UTF_8), respHeaders);
    }

    private HttpResult buildTokenSuccessResponse(TokenRecord tok) {
        JsonObject resp = new JsonObject();
        resp.addProperty("access_token", tok.accessToken);
        resp.addProperty("token_type", "Bearer");
        resp.addProperty("expires_in", ACCESS_TOKEN_TTL_SEC);
        resp.addProperty("refresh_token", tok.refreshToken);
        if (tok.scope != null && !tok.scope.isEmpty()) {
            resp.addProperty("scope", tok.scope);
        }
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("Pragma", "no-cache");
        return new HttpResult(200, "OK", "application/json",
                GSON.toJson(resp).getBytes(StandardCharsets.UTF_8), headers);
    }

    private String validateClientAndRedirect(String clientId, String redirectUri) {
        if (!isAllowedRedirectUri(redirectUri)) {
            return "Redirect URI is not allowed: " + redirectUri;
        }
        RegisteredClient reg = clients.get(clientId);
        if (reg != null) {
            if (!reg.redirectUris.contains(redirectUri)) {
                return "Redirect URI does not match registered client.";
            }
            return null;
        }
        // Static / manual client support (e.g., Gemini Advanced Features or Gemini Enterprise)
        if (STATIC_CLIENT_ID.equals(clientId) || isTrustedAiRedirectUri(redirectUri)) {
            return null;
        }
        return "Unknown OAuth client_id. Re-add the MCP server URL or use Client ID '" + STATIC_CLIENT_ID + "'.";
    }

    private boolean verifyClientSecretIfRequired(String clientId, String clientSecret, String masterApiKey) {
        RegisteredClient reg = clients.get(clientId);
        if (reg != null) {
            if (reg.clientSecret == null || reg.clientSecret.isEmpty() || "none".equals(reg.tokenEndpointAuthMethod)) {
                return true;
            }
            return constantTimeEquals(reg.clientSecret, clientSecret);
        }
        // Static client check: if master key is set and client passed a secret, validate it
        if (STATIC_CLIENT_ID.equals(clientId)) {
            if (masterApiKey == null || masterApiKey.isEmpty()) return true;
            if (clientSecret == null || clientSecret.isEmpty()) return true; // PKCE public flow
            return constantTimeEquals(masterApiKey, clientSecret);
        }
        return true;
    }

    private static boolean isAllowedRedirectUri(String uriStr) {
        if (uriStr == null || uriStr.isEmpty() || uriStr.length() > 2048) return false;
        try {
            URI uri = URI.create(uriStr);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            String lowerScheme = scheme.toLowerCase(Locale.US);
            String lowerHost = host.toLowerCase(Locale.US);
            if ("https".equals(lowerScheme)) {
                return true;
            }
            if ("http".equals(lowerScheme)
                    && ("localhost".equals(lowerHost) || "127.0.0.1".equals(lowerHost) || "::1".equals(lowerHost))) {
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isTrustedAiRedirectUri(String uriStr) {
        try {
            URI uri = URI.create(uriStr);
            String host = uri.getHost();
            if (host == null) return false;
            String h = host.toLowerCase(Locale.US);
            return h.equals("oauth-redirect.googleusercontent.com")
                    || h.equals("oauth-redirect-sandbox.googleusercontent.com")
                    || h.equals("oauth-redirect-test.googleusercontent.com")
                    || h.equals("claude.ai")
                    || h.equals("claude.com")
                    || h.equals("chatgpt.com")
                    || h.equals("localhost")
                    || h.equals("127.0.0.1");
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveClientDisplayName(String clientId, String redirectUri) {
        RegisteredClient reg = clients.get(clientId);
        if (reg != null && reg.clientName != null && !reg.clientName.isEmpty()) {
            return reg.clientName;
        }
        List<String> one = new ArrayList<>();
        one.add(redirectUri);
        return inferClientNameFromRedirects(one);
    }

    private static String inferClientNameFromRedirects(List<String> uris) {
        for (String u : uris) {
            if (u == null) continue;
            String lower = u.toLowerCase(Locale.US);
            if (lower.contains("googleusercontent.com") || lower.contains("google.com")) return "Google Gemini";
            if (lower.contains("claude.ai") || lower.contains("claude.com")) return "Claude";
            if (lower.contains("chatgpt.com") || lower.contains("openai.com")) return "ChatGPT";
            if (lower.contains("localhost") || lower.contains("127.0.0.1")) return "Local AI Client";
        }
        return "External AI Assistant";
    }

    private HttpResult renderConsentPage(
            String clientName,
            String clientId,
            String redirectUri,
            String state,
            String scope,
            String codeChallenge,
            String codeChallengeMethod,
            String resource,
            boolean requireToken,
            String errorMsg
    ) {
        String host = "";
        try {
            URI u = URI.create(redirectUri);
            if (u.getHost() != null) host = u.getHost();
        } catch (Exception ignored) {
        }

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">");
        html.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        html.append("<title>Authorize Sketchware Plus MCP</title>");
        html.append("<style>");
        html.append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;background:#0f172a;color:#e2e8f0;margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:16px;box-sizing:border-box}");
        html.append(".card{background:#1e293b;border:1px solid #334155;border-radius:16px;max-width:440px;width:100%;padding:24px;box-shadow:0 20px 45px rgba(0,0,0,.4)}");
        html.append("h1{margin:0 0 8px;font-size:20px;color:#f8fafc}");
        html.append(".sub{margin:0 0 18px;font-size:14px;color:#94a3b8;line-height:1.5}");
        html.append(".badge{display:inline-block;background:#1d4ed8;color:#dbeafe;font-size:12px;font-weight:600;padding:4px 10px;border-radius:999px;margin-bottom:12px}");
        html.append(".meta{background:#0f172a;border:1px solid #334155;border-radius:10px;padding:12px;font-size:13px;margin-bottom:16px;word-break:break-all}");
        html.append(".meta div{margin:4px 0}.lbl{color:#94a3b8}");
        html.append(".err{background:#7f1d1d;border:1px solid #dc2626;color:#fecaca;border-radius:10px;padding:10px 12px;font-size:13px;margin-bottom:14px}");
        html.append("label{display:block;font-size:13px;font-weight:600;margin-bottom:6px;color:#cbd5e1}");
        html.append("input[type=password],input[type=text]{width:100%;box-sizing:border-box;padding:12px;border-radius:10px;border:1px solid #475569;background:#0f172a;color:#f8fafc;font-size:14px;margin-bottom:16px}");
        html.append(".row{display:flex;gap:10px}");
        html.append("button{flex:1;padding:12px 16px;border-radius:10px;border:none;font-size:14px;font-weight:600;cursor:pointer}");
        html.append(".allow{background:#3b82f6;color:#fff}.allow:hover{background:#2563eb}");
        html.append(".deny{background:#334155;color:#e2e8f0}.deny:hover{background:#475569}");
        html.append(".hint{font-size:12px;color:#94a3b8;margin-top:12px;line-height:1.4}");
        html.append("</style></head><body><div class=\"card\">");
        html.append("<span class=\"badge\">Sketchware Plus • AI Remote Bridge</span>");
        html.append("<h1>Connect ").append(escapeHtml(clientName)).append("</h1>");
        html.append("<p class=\"sub\">Allow this AI assistant to inspect and edit your active Sketchware Plus project over MCP.</p>");
        html.append("<div class=\"meta\">");
        html.append("<div><span class=\"lbl\">Client:</span> ").append(escapeHtml(clientName)).append("</div>");
        if (!host.isEmpty()) {
            html.append("<div><span class=\"lbl\">Callback host:</span> ").append(escapeHtml(host)).append("</div>");
        }
        html.append("<div><span class=\"lbl\">Scope:</span> ").append(escapeHtml(scope)).append("</div>");
        html.append("</div>");
        if (errorMsg != null && !errorMsg.isEmpty()) {
            html.append("<div class=\"err\">").append(escapeHtml(errorMsg)).append("</div>");
        }
        html.append("<form method=\"POST\" action=\"/oauth/authorize\">");
        appendHidden(html, "client_id", clientId);
        appendHidden(html, "redirect_uri", redirectUri);
        appendHidden(html, "state", state);
        appendHidden(html, "scope", scope);
        appendHidden(html, "code_challenge", codeChallenge);
        appendHidden(html, "code_challenge_method", codeChallengeMethod);
        appendHidden(html, "resource", resource);
        if (requireToken) {
            html.append("<label for=\"access_token\">Sketchware Plus Access Token</label>");
            html.append("<input id=\"access_token\" name=\"access_token\" type=\"password\" placeholder=\"Paste swp_... token from Sketchware Plus\" autocomplete=\"off\" autofocus required>");
        }
        html.append("<div class=\"row\">");
        html.append("<button class=\"deny\" type=\"submit\" name=\"decision\" value=\"deny\" formnovalidate>Deny</button>");
        html.append("<button class=\"allow\" type=\"submit\" name=\"decision\" value=\"allow\">Allow &amp; Connect</button>");
        html.append("</div>");
        if (requireToken) {
            html.append("<p class=\"hint\">Find your token in Sketchware Plus → AI Remote Bridge (MCP) → <b>Copy Token</b>.</p>");
        }
        html.append("</form></div></body></html>");

        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("Pragma", "no-cache");
        return new HttpResult(200, "OK", "text/html",
                html.toString().getBytes(StandardCharsets.UTF_8), headers);
    }

    /**
     * Uses a 200 OK meta-refresh + JS navigation page instead of a 302 form redirect
     * so Chrome/Edge never block Google's multi-hop oauth-redirect.googleusercontent.com relay
     * under strict form-action CSP rules.
     */
    private HttpResult renderRedirectPage(String targetUrl) {
        String escapedHtml = escapeHtml(targetUrl);
        String escapedJs = targetUrl.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c");
        String html = "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta http-equiv=\"refresh\" content=\"0;url=" + escapedHtml + "\">"
                + "<title>Connecting to Sketchware Plus...</title>"
                + "<style>body{font-family:sans-serif;background:#0f172a;color:#e2e8f0;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0}"
                + ".box{text-align:center;padding:24px}a{color:#60a5fa}</style></head><body>"
                + "<div class=\"box\"><p>Authorization approved. Returning to your AI assistant...</p>"
                + "<p><a href=\"" + escapedHtml + "\">Continue</a></p></div>"
                + "<script>window.location.replace(\"" + escapedJs + "\");</script>"
                + "</body></html>";

        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("Pragma", "no-cache");
        return new HttpResult(200, "OK", "text/html",
                html.getBytes(StandardCharsets.UTF_8), headers);
    }

    private HttpResult renderErrorPage(String message) {
        String html = "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>Authorization Error</title>"
                + "<style>body{font-family:sans-serif;background:#0f172a;color:#fecaca;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:16px}"
                + ".card{background:#1e293b;border:1px solid #dc2626;border-radius:14px;padding:24px;max-width:440px}</style></head><body>"
                + "<div class=\"card\"><h2>Sketchware Plus OAuth Error</h2><p>" + escapeHtml(message) + "</p></div></body></html>";
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        return new HttpResult(400, "Bad Request", "text/html",
                html.getBytes(StandardCharsets.UTF_8), headers);
    }

    private static HttpResult oauthError(int httpCode, String error, String description) {
        JsonObject err = new JsonObject();
        err.addProperty("error", error);
        err.addProperty("error_description", description);
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("Pragma", "no-cache");
        String statusText = httpCode == 401 ? "Unauthorized" : "Bad Request";
        return new HttpResult(httpCode, statusText, "application/json",
                GSON.toJson(err).getBytes(StandardCharsets.UTF_8), headers);
    }

    private static boolean verifyPkceS256(String codeVerifier, String expectedChallenge) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            String actual = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            return constantTimeEquals(expectedChallenge, actual);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        byte[] ab = a.getBytes(StandardCharsets.UTF_8);
        byte[] bb = b.getBytes(StandardCharsets.UTF_8);
        if (ab.length != bb.length) return false;
        int diff = 0;
        for (int i = 0; i < ab.length; i++) {
            diff |= (ab[i] ^ bb[i]);
        }
        return diff == 0;
    }

    private static String normalizeScope(String rawScope) {
        if (rawScope == null || rawScope.trim().isEmpty()) return SCOPE_MCP;
        Set<String> parts = new LinkedHashSet<>();
        for (String p : rawScope.trim().split("\\s+")) {
            if (!p.isEmpty()) parts.add(p);
        }
        if (parts.isEmpty()) return SCOPE_MCP;
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    private static Map<String, String> parseTokenBody(String contentType, String body) {
        if (body == null || body.trim().isEmpty()) return new HashMap<>();
        String trimmed = body.trim();
        if ((contentType != null && contentType.toLowerCase(Locale.US).contains("application/json"))
                || trimmed.startsWith("{")) {
            Map<String, String> map = new HashMap<>();
            try {
                JsonObject obj = JsonParser.parseString(trimmed).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                    if (e.getValue() != null && e.getValue().isJsonPrimitive()) {
                        map.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            } catch (Exception ignored) {
            }
            return map;
        }
        return parseFormUrlEncoded(trimmed);
    }

    private static Map<String, String> parseFormUrlEncoded(String body) {
        Map<String, String> out = new HashMap<>();
        if (body == null || body.isEmpty()) return out;
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = urlDecode(pair.substring(0, eq));
                String v = urlDecode(pair.substring(eq + 1));
                out.put(k, v);
            }
        }
        return out;
    }

    private static String urlDecode(String s) {
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static void appendHidden(StringBuilder html, String name, String value) {
        html.append("<input type=\"hidden\" name=\"").append(escapeHtml(name))
                .append("\" value=\"").append(escapeHtml(value)).append("\">");
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String randomBase64Url(int byteCount) {
        byte[] buf = new byte[byteCount];
        RANDOM.nextBytes(buf);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private static String stripTrailingSlash(String s) {
        if (s == null) return "";
        String trimmed = s.trim();
        while (trimmed.endsWith("/") && trimmed.length() > 1) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String safe(String s) {
        return s != null ? s.trim() : "";
    }

    private void purgeExpiredAuthCodes() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, AuthCodeRecord>> it = authCodes.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAtMs <= now) {
                it.remove();
            }
        }
    }

    private void pruneExcessClients() {
        if (clients.size() < MAX_CLIENTS) return;
        String oldestKey = null;
        long oldestTs = Long.MAX_VALUE;
        for (Map.Entry<String, RegisteredClient> e : clients.entrySet()) {
            if (e.getValue().issuedAtSec < oldestTs) {
                oldestTs = e.getValue().issuedAtSec;
                oldestKey = e.getKey();
            }
        }
        if (oldestKey != null) clients.remove(oldestKey);
    }

    private void pruneExcessTokens() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, TokenRecord> e : tokensByRefresh.entrySet()) {
            if (e.getValue().refreshExpiresAtMs <= now) {
                tokensByRefresh.remove(e.getKey());
                if (e.getValue().accessToken != null) {
                    tokensByAccess.remove(e.getValue().accessToken);
                }
            }
        }
        while (tokensByRefresh.size() >= MAX_TOKENS) {
            String oldestKey = null;
            long oldestExp = Long.MAX_VALUE;
            for (Map.Entry<String, TokenRecord> e : tokensByRefresh.entrySet()) {
                if (e.getValue().refreshExpiresAtMs < oldestExp) {
                    oldestExp = e.getValue().refreshExpiresAtMs;
                    oldestKey = e.getKey();
                }
            }
            if (oldestKey == null) break;
            TokenRecord removed = tokensByRefresh.remove(oldestKey);
            if (removed != null && removed.accessToken != null) {
                tokensByAccess.remove(removed.accessToken);
            }
        }
    }

    private synchronized void persistState() {
        Context ctx = this.appContext;
        if (ctx == null) return;
        try {
            JsonObject root = new JsonObject();

            JsonArray clientsArr = new JsonArray();
            for (RegisteredClient c : clients.values()) {
                JsonObject obj = new JsonObject();
                obj.addProperty("clientId", c.clientId);
                obj.addProperty("clientSecret", c.clientSecret);
                obj.addProperty("clientName", c.clientName);
                obj.addProperty("tokenEndpointAuthMethod", c.tokenEndpointAuthMethod);
                obj.addProperty("issuedAtSec", c.issuedAtSec);
                JsonArray uris = new JsonArray();
                for (String u : c.redirectUris) uris.add(u);
                obj.add("redirectUris", uris);
                clientsArr.add(obj);
            }
            root.add("clients", clientsArr);

            long now = System.currentTimeMillis();
            JsonArray tokensArr = new JsonArray();
            for (TokenRecord t : tokensByRefresh.values()) {
                if (t.refreshExpiresAtMs <= now) continue;
                JsonObject obj = new JsonObject();
                obj.addProperty("accessToken", t.accessToken);
                obj.addProperty("refreshToken", t.refreshToken);
                obj.addProperty("clientId", t.clientId);
                obj.addProperty("scope", t.scope);
                obj.addProperty("resource", t.resource);
                obj.addProperty("accessExpiresAtMs", t.accessExpiresAtMs);
                obj.addProperty("refreshExpiresAtMs", t.refreshExpiresAtMs);
                tokensArr.add(obj);
            }
            root.add("tokens", tokensArr);

            SharedPreferences sp = ctx.getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE);
            sp.edit().putString(KEY_STATE_JSON, GSON.toJson(root)).apply();
        } catch (Exception ignored) {
        }
    }

    private synchronized void loadPersistedState() {
        Context ctx = this.appContext;
        if (ctx == null) return;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE);
            String json = sp.getString(KEY_STATE_JSON, null);
            if (json == null || json.isEmpty()) return;
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();

            if (root.has("clients") && root.get("clients").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("clients")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    RegisteredClient c = new RegisteredClient();
                    c.clientId = obj.has("clientId") ? obj.get("clientId").getAsString() : "";
                    c.clientSecret = obj.has("clientSecret") ? obj.get("clientSecret").getAsString() : "";
                    c.clientName = obj.has("clientName") ? obj.get("clientName").getAsString() : "MCP Client";
                    c.tokenEndpointAuthMethod = obj.has("tokenEndpointAuthMethod") ? obj.get("tokenEndpointAuthMethod").getAsString() : "client_secret_post";
                    c.issuedAtSec = obj.has("issuedAtSec") ? obj.get("issuedAtSec").getAsLong() : 0L;
                    if (obj.has("redirectUris") && obj.get("redirectUris").isJsonArray()) {
                        for (JsonElement u : obj.getAsJsonArray("redirectUris")) {
                            if (u.isJsonPrimitive()) c.redirectUris.add(u.getAsString());
                        }
                    }
                    if (!c.clientId.isEmpty() && !c.redirectUris.isEmpty()) {
                        clients.put(c.clientId, c);
                    }
                }
            }

            long now = System.currentTimeMillis();
            if (root.has("tokens") && root.get("tokens").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("tokens")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    TokenRecord t = new TokenRecord();
                    t.accessToken = obj.has("accessToken") ? obj.get("accessToken").getAsString() : "";
                    t.refreshToken = obj.has("refreshToken") ? obj.get("refreshToken").getAsString() : "";
                    t.clientId = obj.has("clientId") ? obj.get("clientId").getAsString() : "";
                    t.scope = obj.has("scope") ? obj.get("scope").getAsString() : SCOPE_MCP;
                    t.resource = obj.has("resource") ? obj.get("resource").getAsString() : "";
                    t.accessExpiresAtMs = obj.has("accessExpiresAtMs") ? obj.get("accessExpiresAtMs").getAsLong() : 0L;
                    t.refreshExpiresAtMs = obj.has("refreshExpiresAtMs") ? obj.get("refreshExpiresAtMs").getAsLong() : 0L;
                    if (!t.refreshToken.isEmpty() && t.refreshExpiresAtMs > now) {
                        tokensByRefresh.put(t.refreshToken, t);
                        if (!t.accessToken.isEmpty() && t.accessExpiresAtMs > now) {
                            tokensByAccess.put(t.accessToken, t);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }
}
