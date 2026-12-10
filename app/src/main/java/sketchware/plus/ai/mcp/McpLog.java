package sketchware.plus.ai.mcp;

import android.util.Base64;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import sketchware.plus.utility.FileUtil;

/**
 * Records every auto-approved MCP action along with pre-mutation file snapshots
 * so any action can be undone from the MCP Manager UI or via undo_action.
 */
public final class McpLog {

    public interface Listener {
        void onLogUpdated(String scId);
    }

    public static final class FileSnapshot {
        public String path;
        public boolean existed;
        public String contentBase64;

        public FileSnapshot() {
        }

        public FileSnapshot(String path, boolean existed, String contentBase64) {
            this.path = path;
            this.existed = existed;
            this.contentBase64 = contentBase64;
        }
    }

    public static final class Entry {
        public String id;
        public String timestamp;
        public String tool;
        public String summary;
        public boolean success;
        public String error;
        public boolean undone;
        public List<FileSnapshot> snapshots = new ArrayList<>();

        public boolean canUndo() {
            return success && !undone && snapshots != null && !snapshots.isEmpty();
        }
    }

    private static final int MAX_ENTRIES = 150;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<ArrayList<Entry>>() {}.getType();
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private McpLog() {
    }

    public static void addListener(Listener listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    private static void notifyListeners(String scId) {
        for (Listener listener : LISTENERS) {
            try {
                listener.onLogUpdated(scId);
            } catch (Exception ignored) {
            }
        }
    }

    private static String getLogPath(String scId) {
        return FileUtil.getExternalStorageDir() + "/.sketchware/data/" + scId + "/mcp_action_log.json";
    }

    public static FileSnapshot captureSnapshot(File file) {
        if (file == null) return null;
        String path = file.getAbsolutePath();
        if (!file.exists() || !file.isFile()) {
            return new FileSnapshot(path, false, null);
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int len;
            while ((len = fis.read(buf)) != -1) {
                baos.write(buf, 0, len);
            }
            byte[] bytes = baos.toByteArray();
            return new FileSnapshot(path, true, Base64.encodeToString(bytes, Base64.NO_WRAP));
        } catch (Exception e) {
            return new FileSnapshot(path, true, "");
        }
    }

    public static FileSnapshot captureSnapshot(String path) {
        return path == null ? null : captureSnapshot(new File(path));
    }

    public static synchronized List<Entry> getEntries(String scId) {
        String path = getLogPath(scId);
        if (!FileUtil.isExistFile(path)) {
            return new ArrayList<>();
        }
        try {
            ArrayList<Entry> list = GSON.fromJson(FileUtil.readFile(path), LIST_TYPE);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static synchronized void saveEntries(String scId, List<Entry> entries) {
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
        FileUtil.writeFile(getLogPath(scId), GSON.toJson(entries));
        notifyListeners(scId);
    }

    public static synchronized Entry record(
            String scId,
            String tool,
            String summary,
            List<FileSnapshot> snapshots,
            boolean success,
            String error
    ) {
        Entry entry = new Entry();
        entry.id = UUID.randomUUID().toString().substring(0, 8);
        entry.timestamp = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        entry.tool = tool;
        entry.summary = summary != null ? summary : tool;
        entry.success = success;
        entry.error = error;
        entry.undone = false;
        if (snapshots != null) {
            for (FileSnapshot snap : snapshots) {
                if (snap != null) entry.snapshots.add(snap);
            }
        }
        List<Entry> entries = getEntries(scId);
        entries.add(0, entry);
        saveEntries(scId, entries);
        return entry;
    }

    public static synchronized String undo(String scId, String actionId) {
        List<Entry> entries = getEntries(scId);
        Entry target = null;
        for (Entry entry : entries) {
            if (actionId == null || actionId.trim().isEmpty()) {
                if (entry.canUndo()) {
                    target = entry;
                    break;
                }
            } else if (actionId.equals(entry.id)) {
                target = entry;
                break;
            }
        }
        if (target == null) {
            return "No undoable action found" + (actionId != null ? " for id: " + actionId : "");
        }
        if (!target.canUndo()) {
            return "Action " + target.id + " cannot be undone (already undone or read-only).";
        }

        List<FileSnapshot> reversed = new ArrayList<>(target.snapshots);
        Collections.reverse(reversed);
        for (FileSnapshot snap : reversed) {
            File file = new File(snap.path);
            if (!snap.existed) {
                if (file.exists()) {
                    file.delete();
                }
            } else {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                byte[] bytes = snap.contentBase64 != null
                        ? Base64.decode(snap.contentBase64, Base64.NO_WRAP)
                        : new byte[0];
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    fos.write(bytes);
                } catch (Exception e) {
                    return "Failed to restore " + snap.path + ": " + e.getMessage();
                }
            }
        }

        target.undone = true;
        saveEntries(scId, entries);
        return null; // null = success
    }

    public static synchronized void clear(String scId) {
        saveEntries(scId, new ArrayList<>());
    }
}
