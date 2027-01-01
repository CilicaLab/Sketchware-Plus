package sketchware.plus.utility;

import android.content.Context;
import android.util.Log;

import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class ProjectCacheManager {

    private static final String TAG = "ProjectCacheManager";
    private static final String CACHE_FILE_NAME = "projects_cache.json";

    public static List<HashMap<String, Object>> loadCache(Context context) {
        if (context == null) return new ArrayList<>();

        File cacheFile = new File(context.getCacheDir(), CACHE_FILE_NAME);
        if (!cacheFile.exists() || cacheFile.length() == 0) {
            return new ArrayList<>();
        }

        try (FileInputStream fis = new FileInputStream(cacheFile);
             Reader reader = new InputStreamReader(fis, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<List<HashMap<String, Object>>>() {}.getType();
            List<HashMap<String, Object>> cached = GsonUtils.getGson().fromJson(reader, type);
            if (cached != null) {
                return cached;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading project cache", e);
        }

        return new ArrayList<>();
    }

    public static void saveCache(Context context, List<HashMap<String, Object>> projects) {
        if (context == null) return;

        File cacheFile = new File(context.getCacheDir(), CACHE_FILE_NAME);
        File tempFile = new File(context.getCacheDir(), CACHE_FILE_NAME + ".tmp");

        try (FileOutputStream fos = new FileOutputStream(tempFile);
             Writer writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
            GsonUtils.getGson().toJson(projects, writer);
            writer.flush();

            if (tempFile.exists()) {
                if (cacheFile.exists()) {
                    cacheFile.delete();
                }
                tempFile.renameTo(cacheFile);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error saving project cache", e);
        }
    }

    public static void clearCache(Context context) {
        if (context == null) return;
        try {
            File cacheFile = new File(context.getCacheDir(), CACHE_FILE_NAME);
            if (cacheFile.exists()) {
                cacheFile.delete();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error clearing project cache", e);
        }
    }
}
