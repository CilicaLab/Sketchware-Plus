package sketchware.plus.ai;

import android.content.Context;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import a.a.a.eC;
import a.a.a.hC;
import a.a.a.jC;
import a.a.a.yq;

public class SketchwareManifestBridge {

    public static void setLogPath(String path) {
    }

    public static void log(String scId, String message) {
        android.util.Log.d("SketchwareManifestBridge", message);
    }

    /**
     * Generates the raw AndroidManifest.xml for the project exactly as Sketchware builds it.
     */
    public static String getRawManifest(Context context, String scId) {
        log(scId, "[getRawManifest] Starting manifest generation for scId: " + scId);
        try {
            eC dataManager = jC.a(scId);
            hC fileManager = jC.b(scId);
            yq workspace = new yq(context, scId);
            String manifest = workspace.getFileSrc("AndroidManifest.xml", fileManager, dataManager, jC.c(scId));
            boolean success = manifest != null && !manifest.isEmpty();
            String result = success ? manifest : "<!-- Empty manifest -->";
            log(scId, "[getRawManifest] Success: " + success + " | Generated Manifest Length: " + (manifest != null ? manifest.length() : 0) + " chars.");
            return result;
        } catch (Exception e) {
            log(scId, "[getRawManifest] ERROR generating manifest: " + e.getMessage());
            e.printStackTrace();
            return "<!-- Error generating manifest: " + e.getMessage() + " -->";
        }
    }

    /**
     * Extracts specific sections from the generated AndroidManifest.xml.
     * @param section "permissions", "components", "application_attributes", "activities", or "full"
     */
    public static String getManifestSection(Context context, String scId, String section) {
        log(scId, "[getManifestSection] Requested Section: '" + section + "' for scId: " + scId);
        String fullManifest = getRawManifest(context, scId);
        if (fullManifest.startsWith("<!-- Error")) {
            log(scId, "[getManifestSection] Aborted due to raw manifest error.");
            return fullManifest;
        }

        String sec = section != null ? section.toLowerCase().trim() : "full";
        log(scId, "[getManifestSection] Normalized Section: " + sec);

        switch (sec) {
            case "permissions": {
                StringBuilder sb = new StringBuilder("<!-- PERMISSIONS -->\n");
                Matcher m = Pattern.compile("<uses-permission[^>]*/>", Pattern.CASE_INSENSITIVE).matcher(fullManifest);
                int count = 0;
                while (m.find()) {
                    sb.append(m.group()).append("\n");
                    count++;
                }
                log(scId, "[getManifestSection -> permissions] Found " + count + " permissions.");
                return sb.toString().trim();
            }
            case "components":
            case "activities": {
                StringBuilder sb = new StringBuilder("<!-- COMPONENTS & ACTIVITIES -->\n");
                Pattern p = Pattern.compile("<(activity|service|receiver|provider)[\\s\\S]*?</\\1>|<(activity|service|receiver|provider)[^>]*/>", Pattern.CASE_INSENSITIVE);
                Matcher m = p.matcher(fullManifest);
                int count = 0;
                while (m.find()) {
                    sb.append(m.group()).append("\n\n");
                    count++;
                }
                log(scId, "[getManifestSection -> components/activities] Found " + count + " components/activities.");
                return sb.toString().trim();
            }
            case "application_attributes": {
                Matcher m = Pattern.compile("<application[^>]*>", Pattern.CASE_INSENSITIVE).matcher(fullManifest);
                if (m.find()) {
                    String attr = m.group();
                    log(scId, "[getManifestSection -> application_attributes] Found application attributes tag.");
                    return "<!-- APPLICATION ATTRIBUTES -->\n" + attr;
                }
                log(scId, "[getManifestSection -> application_attributes] Application tag not found.");
                return "<!-- Application tag not found -->";
            }
            default:
                log(scId, "[getManifestSection -> default] Full manifest request disabled.");
                return "<!-- Full manifest dumping is disabled. Please query specific sections like 'permissions', 'components', 'activities', or 'application_attributes', or use search_manifest. -->";
        }
    }

    /**
     * Retrieves specific line or line range from AndroidManifest.xml.
     */
    public static String getManifestLines(Context context, String scId, int startLine, int endLine) {
        String fullManifest = getRawManifest(context, scId);
        if (fullManifest.startsWith("<!-- Error")) {
            return fullManifest;
        }

        String[] lines = fullManifest.split("\n");
        int total = lines.length;

        if (startLine < 1) startLine = 1;
        if (startLine > total) {
            return "Requested line " + startLine + " is out of bounds. AndroidManifest.xml has " + total + " lines total.";
        }

        if (endLine <= 0) {
            // Single line with context (2 before, 2 after)
            int ctxStart = Math.max(1, startLine - 2);
            int ctxEnd = Math.min(total, startLine + 2);
            StringBuilder sb = new StringBuilder("<!-- MANIFEST CONTENT FOR LINE " + startLine + " (Total lines: " + total + ") -->\n");
            for (int i = ctxStart; i <= ctxEnd; i++) {
                sb.append("Line ").append(i).append(i == startLine ? " > " : "   ").append(lines[i - 1]).append("\n");
            }
            return sb.toString().trim();
        } else {
            // Line range
            if (endLine < startLine) endLine = startLine;
            if (endLine > total) endLine = total;
            StringBuilder sb = new StringBuilder("<!-- MANIFEST CONTENT FOR LINES " + startLine + "-" + endLine + " (Total lines: " + total + ") -->\n");
            for (int i = startLine; i <= endLine; i++) {
                sb.append("Line ").append(i).append(": ").append(lines[i - 1]).append("\n");
            }
            return sb.toString().trim();
        }
    }

    /**
     * Searches for entries in the AndroidManifest.xml matching a query or line number/range.
     */
    public static String searchManifest(Context context, String scId, String query) {
        log(scId, "[searchManifest] Input Query: '" + query + "' for scId: " + scId);
        String fullManifest = getRawManifest(context, scId);
        if (fullManifest.startsWith("<!-- Error")) {
            log(scId, "[searchManifest] Aborted due to raw manifest error.");
            return fullManifest;
        }

        if (query == null || query.trim().isEmpty() || "all".equalsIgnoreCase(query.trim()) || "full".equalsIgnoreCase(query.trim())) {
            log(scId, "[searchManifest] Query is empty, 'all', or 'full'. Returning search instructions.");
            return "Please provide a specific search query (e.g. 'permission', 'activity', 'service', 'receiver', 'CAMERA', or a line number like '4' or '4-10') to search AndroidManifest.xml.";
        }

        String cleanQ = query.trim();

        // Auto-detect line range query: e.g. "4-10", "line 4-10", "4 to 10"
        Matcher rangeMatcher = Pattern.compile("^(?:line\\s*)?(\\d+)\\s*(?:-|to)\\s*(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(cleanQ);
        if (rangeMatcher.matches()) {
            int start = Integer.parseInt(rangeMatcher.group(1));
            int end = Integer.parseInt(rangeMatcher.group(2));
            return getManifestLines(context, scId, start, end);
        }

        // Auto-detect single line query: e.g. "4", "line 4"
        Matcher singleLineMatcher = Pattern.compile("^(?:line\\s*)?(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(cleanQ);
        if (singleLineMatcher.matches()) {
            int targetLine = Integer.parseInt(singleLineMatcher.group(1));
            return getManifestLines(context, scId, targetLine, 0);
        }

        String qLower = cleanQ.toLowerCase();
        String[] lines = fullManifest.split("\n");
        StringBuilder sb = new StringBuilder("<!-- SEARCH RESULTS FOR '" + query + "' -->\n");
        int count = 0;

        for (int i = 0; i < lines.length; i++) {
            if (lines[i].toLowerCase().contains(qLower)) {
                int start = Math.max(0, i - 2);
                int end = Math.min(lines.length - 1, i + 2);
                sb.append("Line ").append(i + 1).append(":\n");
                for (int j = start; j <= end; j++) {
                    sb.append(j == i ? " > " : "   ").append(lines[j]).append("\n");
                }
                sb.append("\n");
                count++;
            }
        }

        log(scId, "[searchManifest] Search completed for '" + query + "' -> Match count: " + count);

        if (count == 0) {
            return "No entries matching '" + query + "' found in AndroidManifest.xml.";
        }
        return sb.toString().trim();
    }
}
