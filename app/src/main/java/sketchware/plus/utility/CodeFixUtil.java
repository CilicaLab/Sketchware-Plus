package sketchware.plus.utility;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CodeFixUtil {

    private static final Pattern DECL_PATTERN = Pattern.compile(
            "(?m)^(\\s*(?:[a-zA-Z0-9_$.<>\\[\\]]+\\s+)+)binding\\.([a-zA-Z0-9_]+)(\\s*=)"
    );

    /**
     * Fixes invalid variable declarations caused by ViewBinding prefix prepending to local variable names,
     * e.g., "DownloadManager.Request binding.webview1a = ..." -> "DownloadManager.Request webview1a = ..."
     * and updates any local references to "binding.webview1a" in that same block of code.
     */
    public static String fixBindingVarDeclarations(String code) {
        if (code == null || !code.contains("binding.")) return code;

        Matcher matcher = DECL_PATTERN.matcher(code);
        Set<String> fixedLocalVars = new HashSet<>();

        while (matcher.find()) {
            fixedLocalVars.add(matcher.group(2));
        }

        if (fixedLocalVars.isEmpty()) {
            return code;
        }

        String result = DECL_PATTERN.matcher(code).replaceAll("$1$2$3");

        for (String localVar : fixedLocalVars) {
            result = result.replaceAll("\\bbinding\\." + Pattern.quote(localVar) + "\\b", localVar);
        }

        return result;
    }

    /**
     * Fixes bare `showMessage(...)` calls inside inner class scopes (like DownloadListener, BroadcastReceiver)
     * by qualifying them with `SketchwareUtil.showMessage(getApplicationContext(), ...)`.
     */
    public static String fixBareShowMessage(String code) {
        if (code == null || !code.contains("showMessage(")) return code;
        return code.replaceAll("(?<!SketchwareUtil\\.)\\bshowMessage\\(", "SketchwareUtil.showMessage(getApplicationContext(), ");
    }

    /**
     * Sanitizes generated listener/block code for both ViewBinding ON and OFF modes.
     */
    public static String sanitizeGeneratedCode(String code, boolean isViewBindingEnabled) {
        if (code == null) return "";
        String result = code;
        if (isViewBindingEnabled) {
            result = fixBindingVarDeclarations(result);
        }
        result = fixBareShowMessage(result);
        return result;
    }
}
