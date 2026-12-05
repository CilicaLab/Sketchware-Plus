package sketchware.plus.ai;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SketchwareManifestBridge {
    static String getManifestSection(String fullManifest, String section) {
        String sec = section == null ? "full" : section.trim().toLowerCase(Locale.ROOT);
        if ("full".equals(sec) || "all".equals(sec)) return fullManifest;
        if ("application_attributes".equals(sec)) {
            Matcher app = Pattern.compile("<application\\b[^>]*>").matcher(fullManifest);
            return app.find() ? app.group() : "No application tag found.";
        }
        String tag = switch (sec) {
            case "permissions" -> "uses-permission(?:-sdk-23)?";
            case "activities" -> "activity(?:-alias)?";
            case "components" -> "activity(?:-alias)?|service|receiver|provider";
            default -> throw new IllegalArgumentException("Unknown manifest section " + section);
        };
        Matcher elements = Pattern.compile("<(" + tag + ")(?=[\\s/>])[^>]*?(?:/>|>[\\s\\S]*?</\\1\\s*>)").matcher(fullManifest);
        StringBuilder output = new StringBuilder();
        while (elements.find()) output.append(elements.group()).append("\n");
        return output.toString();
    }

    /**
     * Retrieves specific line or line range from AndroidManifest.xml.
     */
    static String getManifestLines(String fullManifest, int startLine, int endLine) {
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
    public static String searchManifest(String fullManifest, String query) {
        if (query == null || query.trim().isEmpty()) return "Supply a keyword or line range, or use get_manifest_xml.";
        if ("all".equalsIgnoreCase(query.trim()) || "full".equalsIgnoreCase(query.trim())) return fullManifest;
        String cleanQ = query.trim();

        // Auto-detect line range query: e.g. "4-10", "line 4-10", "4 to 10"
        Matcher rangeMatcher = Pattern.compile("^(?:line\\s*)?(\\d+)\\s*(?:-|to)\\s*(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(cleanQ);
        if (rangeMatcher.matches()) {
            int start = Integer.parseInt(rangeMatcher.group(1));
            int end = Integer.parseInt(rangeMatcher.group(2));
            return getManifestLines(fullManifest, start, end);
        }

        // Auto-detect single line query: e.g. "4", "line 4"
        Matcher singleLineMatcher = Pattern.compile("^(?:line\\s*)?(\\d+)$", Pattern.CASE_INSENSITIVE).matcher(cleanQ);
        if (singleLineMatcher.matches()) {
            int targetLine = Integer.parseInt(singleLineMatcher.group(1));
            return getManifestLines(fullManifest, targetLine, 0);
        }

        String qLower = cleanQ.toLowerCase(Locale.ROOT);
        String[] lines = fullManifest.split("\n");
        StringBuilder sb = new StringBuilder();
        int lastShown = -1;
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].toLowerCase(Locale.ROOT).contains(qLower)) continue;
            int start = Math.max(lastShown + 1, Math.max(0, i - 2));
            int end = Math.min(lines.length - 1, i + 2);
            if (lastShown >= 0 && start > lastShown + 1) sb.append("...\n");
            for (int j = start; j <= end; j++) sb.append(j + 1).append(": ").append(lines[j]).append("\n");
            lastShown = end;
        }
        return sb.length() == 0 ? "No entries matching '" + query + "' found in AndroidManifest.xml." : sb.toString();
    }
}
