package sketchware.plus.git;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Handles communication with the GitHub REST API and secure local token storage.
 */
public class GitHubApiClient {

    private static final String PREF_NAME = "sketchware_plus_github_prefs";
    private static final String KEY_TOKEN = "github_token";
    private static final String KEY_USERNAME = "github_username";
    private static final String KEY_EMAIL = "github_email";

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final OkHttpClient httpClient;
    private final ExecutorService executor;
    private final Handler mainHandler;

    public interface ApiCallback<T> {
        void onSuccess(T result);
        void onError(String errorMessage);
    }

    public static class GitHubUser {
        public final String login;
        public final String name;
        public final String email;
        public final String avatarUrl;

        public GitHubUser(String login, String name, String email, String avatarUrl) {
            this.login = login;
            this.name = name;
            this.email = email;
            this.avatarUrl = avatarUrl;
        }
    }

    public static class RepositoryInfo {
        public final String name;
        public final String fullName;
        public final String cloneUrlHttp;
        public final String cloneUrlSsh;
        public final boolean isPrivate;

        public RepositoryInfo(String name, String fullName, String cloneUrlHttp, String cloneUrlSsh, boolean isPrivate) {
            this.name = name;
            this.fullName = fullName;
            this.cloneUrlHttp = cloneUrlHttp;
            this.cloneUrlSsh = cloneUrlSsh;
            this.isPrivate = isPrivate;
        }
    }

    public static class PullRequestInfo {
        public final long id;
        public final int number;
        public final String title;
        public final String body;
        public final String state;
        public final String author;
        public final String authorAvatarUrl;
        public final String headBranch;
        public final String baseBranch;
        public final String htmlUrl;
        public final String createdAt;

        public PullRequestInfo(long id, int number, String title, String body, String state,
                               String author, String authorAvatarUrl, String headBranch, String baseBranch,
                               String htmlUrl, String createdAt) {
            this.id = id;
            this.number = number;
            this.title = title != null ? title : "";
            this.body = body != null ? body : "";
            this.state = state != null ? state : "open";
            this.author = author != null ? author : "Unknown";
            this.authorAvatarUrl = authorAvatarUrl != null ? authorAvatarUrl : "";
            this.headBranch = headBranch != null ? headBranch : "";
            this.baseBranch = baseBranch != null ? baseBranch : "";
            this.htmlUrl = htmlUrl != null ? htmlUrl : "";
            this.createdAt = createdAt != null ? createdAt : "";
        }
    }

    public GitHubApiClient() {
        this.httpClient = new OkHttpClient.Builder().build();
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    private <T> void postSuccess(ApiCallback<T> callback, T result) {
        if (callback != null) {
            mainHandler.post(() -> callback.onSuccess(result));
        }
    }

    private <T> void postError(ApiCallback<T> callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    // --- Token Storage ---

    public static String getStoredToken(Context context) {
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return pref.getString(KEY_TOKEN, "");
    }

    public static String getStoredUsername(Context context) {
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return pref.getString(KEY_USERNAME, "");
    }

    public static String getStoredEmail(Context context) {
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return pref.getString(KEY_EMAIL, "");
    }

    public static void saveCredentials(Context context, String token, String username, String email) {
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        pref.edit()
                .putString(KEY_TOKEN, token != null ? token.trim() : "")
                .putString(KEY_USERNAME, username != null ? username.trim() : "")
                .putString(KEY_EMAIL, email != null ? email.trim() : "")
                .apply();
    }

    public static void clearCredentials(Context context) {
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        pref.edit().clear().apply();
    }

    public static boolean isLoggedIn(Context context) {
        String token = getStoredToken(context);
        return token != null && !token.trim().isEmpty();
    }

    // --- API Methods ---

    /**
     * Fetches current authenticated GitHub user profile.
     */
    public void fetchUserProfile(String token, ApiCallback<GitHubUser> callback) {
        executor.execute(() -> {
            Request request = new Request.Builder()
                    .url("https://api.github.com/user")
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/vnd.github+json")
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    JSONObject json = new JSONObject(response.body().string());
                    String login = json.optString("login");
                    String name = json.optString("name", login);
                    String email = json.optString("email", "");
                    String avatarUrl = json.optString("avatar_url", "");

                    GitHubUser user = new GitHubUser(login, name, email, avatarUrl);
                    postSuccess(callback, user);
                } else {
                    postError(callback, "GitHub API error " + response.code() + ": " + response.message());
                }
            } catch (Exception e) {
                postError(callback, "Network error: " + e.getMessage());
            }
        });
    }

    /**
     * Creates a new GitHub repository for the authenticated user.
     */
    public void createRepository(String token, String repoName, String description, boolean isPrivate, ApiCallback<RepositoryInfo> callback) {
        executor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("name", repoName);
                payload.put("description", description != null ? description : "Sketchware Plus Project");
                payload.put("private", isPrivate);
                payload.put("auto_init", false);

                RequestBody body = RequestBody.create(payload.toString(), JSON);
                Request request = new Request.Builder()
                        .url("https://api.github.com/user/repos")
                        .header("Authorization", "Bearer " + token)
                        .header("Accept", "application/vnd.github+json")
                        .post(body)
                        .build();

                try (Response response = httpClient.newCall(request).execute()) {
                    if (response.isSuccessful() && response.body() != null) {
                        JSONObject json = new JSONObject(response.body().string());
                        RepositoryInfo info = new RepositoryInfo(
                                json.optString("name"),
                                json.optString("full_name"),
                                json.optString("clone_url"),
                                json.optString("ssh_url"),
                                json.optBoolean("private")
                        );
                        postSuccess(callback, info);
                    } else {
                        String errBody = response.body() != null ? response.body().string() : "";
                        postError(callback, "Failed to create repo (" + response.code() + "): " + errBody);
                    }
                }
            } catch (Exception e) {
                postError(callback, "Error creating repository: " + e.getMessage());
            }
        });
    }

    /**
     * Lists user repositories.
     */
    public void listRepositories(String token, ApiCallback<List<RepositoryInfo>> callback) {
        executor.execute(() -> {
            Request request = new Request.Builder()
                    .url("https://api.github.com/user/repos?sort=updated&per_page=100")
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/vnd.github+json")
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    JSONArray array = new JSONArray(response.body().string());
                    List<RepositoryInfo> list = new ArrayList<>();
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject json = array.getJSONObject(i);
                        list.add(new RepositoryInfo(
                                json.optString("name"),
                                json.optString("full_name"),
                                json.optString("clone_url"),
                                json.optString("ssh_url"),
                                json.optBoolean("private")
                        ));
                    }
                    postSuccess(callback, list);
                } else {
                    postError(callback, "Failed to fetch repos: " + response.code());
                }
            } catch (Exception e) {
                postError(callback, "Network error listing repositories: " + e.getMessage());
            }
        });
    }

    /**
     * Fetches open and closed pull requests for the repository.
     */
    public void fetchPullRequests(String token, String owner, String repo, ApiCallback<List<PullRequestInfo>> callback) {
        executor.execute(() -> {
            Request.Builder requestBuilder = new Request.Builder()
                    .url("https://api.github.com/repos/" + owner + "/" + repo + "/pulls?state=all&per_page=30")
                    .header("Accept", "application/vnd.github+json");

            if (token != null && !token.trim().isEmpty()) {
                requestBuilder.header("Authorization", "Bearer " + token);
            }

            try (Response response = httpClient.newCall(requestBuilder.build()).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    JSONArray array = new JSONArray(response.body().string());
                    List<PullRequestInfo> list = new ArrayList<>();
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject json = array.getJSONObject(i);
                        JSONObject user = json.optJSONObject("user");
                        JSONObject head = json.optJSONObject("head");
                        JSONObject base = json.optJSONObject("base");

                        list.add(new PullRequestInfo(
                                json.optLong("id"),
                                json.optInt("number"),
                                json.optString("title"),
                                json.optString("body"),
                                json.optString("state"),
                                user != null ? user.optString("login") : "Unknown",
                                user != null ? user.optString("avatar_url") : "",
                                head != null ? head.optString("ref") : "",
                                base != null ? base.optString("ref") : "",
                                json.optString("html_url"),
                                json.optString("created_at")
                        ));
                    }
                    postSuccess(callback, list);
                } else {
                    postError(callback, "Failed to fetch Pull Requests (" + response.code() + "): " + response.message());
                }
            } catch (Exception e) {
                postError(callback, "Error fetching Pull Requests: " + e.getMessage());
            }
        });
    }

    /**
     * Extracts owner and repository name from a remote Git URL.
     */
    public static String[] extractOwnerAndRepo(String remoteUrl) {
        if (remoteUrl == null || remoteUrl.trim().isEmpty()) return null;
        String cleanUrl = remoteUrl.trim();
        if (cleanUrl.endsWith(".git")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 4);
        }
        if (cleanUrl.startsWith("https://github.com/")) {
            cleanUrl = cleanUrl.substring("https://github.com/".length());
        } else if (cleanUrl.startsWith("http://github.com/")) {
            cleanUrl = cleanUrl.substring("http://github.com/".length());
        } else if (cleanUrl.startsWith("git@github.com:")) {
            cleanUrl = cleanUrl.substring("git@github.com:".length());
        } else if (cleanUrl.contains("github.com/")) {
            cleanUrl = cleanUrl.substring(cleanUrl.indexOf("github.com/") + "github.com/".length());
        }
        String[] parts = cleanUrl.split("/");
        if (parts.length >= 2) {
            return new String[]{parts[0], parts[1]};
        }
        return null;
    }
}
