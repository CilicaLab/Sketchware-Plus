package sketchware.plus.ai;

import android.content.Context;
import android.util.Log;
import android.util.Pair;

import com.besome.sketch.beans.BlockBean;
import com.besome.sketch.beans.ComponentBean;
import com.besome.sketch.beans.EventBean;
import com.besome.sketch.beans.ProjectFileBean;
import com.besome.sketch.beans.ViewBean;
import com.besome.sketch.editor.LogicEditorActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import a.a.a.eC;
import a.a.a.hC;
import a.a.a.jC;
import a.a.a.uq;
import mod.hey.studios.build.BuildSettings;
import mod.hey.studios.moreblock.ReturnMoreblockManager;
import mod.hey.studios.project.ProjectSettings;

/**
 * Static helper utilities for SK Assistant project structure operations.
 * Handles canonical javaName resolution, structure reporting, and safe eC/hC mutations.
 */
public class ProjectStructureAide {

    private static final String TAG = "ProjectStructureAide";

    private static final Set<String> JAVA_KEYWORDS = new HashSet<>(Arrays.asList(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
            "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
            "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
            "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp", "super",
            "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void", "volatile", "while"
    ));

    private static final Set<String> RESERVED_LITERALS = new HashSet<>(Arrays.asList(
            "true", "false", "null"
    ));

    private static final Set<String> GENERATED_METHOD_NAMES = new HashSet<>(Arrays.asList(
            "oncreate", "onstart", "onresume", "onpause", "onstop", "ondestroy", "onbackpressed",
            "initialize", "initializelogic", "onactivityresult"
    ));

    /**
     * Returns the default activity javaName for the project (first activity or MainActivity.java).
     */
    public static String getDefaultJavaName(String scId) {
        if (scId != null && !scId.trim().isEmpty()) {
            hC fileManager = jC.b(scId);
            if (fileManager != null && fileManager.c != null) {
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb != null && pfb.getJavaName() != null) return pfb.getJavaName();
                }
            }
        }
        return "MainActivity.java";
    }

    /**
     * Resolves various alias forms ("main", "main.xml", "MainActivity", "MainActivity.java")
     * into the canonical Java file key used by eC maps (e.g. "MainActivity.java").
     * Checks against the actual activity list in the project.
     * Returns defaultJavaName if input is empty, or null if input does not match any existing activity.
     */
    public static String findActivityJavaName(String scId, String input, String defaultJavaName) {
        if (scId != null && !scId.trim().isEmpty()) {
            hC fileManager = jC.b(scId);
            if (fileManager != null && fileManager.c != null && !fileManager.c.isEmpty()) {
                if (input == null || input.trim().isEmpty()) {
                    if (defaultJavaName != null && !defaultJavaName.trim().isEmpty()) {
                        for (ProjectFileBean pfb : fileManager.c) {
                            if (pfb != null && defaultJavaName.equalsIgnoreCase(pfb.getJavaName())) {
                                return pfb.getJavaName();
                            }
                        }
                    }
                    return fileManager.c.get(0).getJavaName();
                }

                String trimmed = input.trim();
                String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
                String normalized = lower;
                if (normalized.endsWith(".java")) {
                    normalized = normalized.substring(0, normalized.length() - 5).trim();
                } else if (normalized.endsWith(".xml")) {
                    normalized = normalized.substring(0, normalized.length() - 4).trim();
                }
                String normalizedNoAct = normalized;
                if (normalizedNoAct.endsWith("activity")) {
                    normalizedNoAct = normalizedNoAct.substring(0, normalizedNoAct.length() - 8).trim();
                }

                // 1. Exact or normalized equality match against activities
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb == null) continue;
                    String pfbFileName = pfb.fileName != null ? pfb.fileName.trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbJavaName = pfb.getJavaName() != null ? pfb.getJavaName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbXmlName = pfb.getXmlName() != null ? pfb.getXmlName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbActName = pfb.getActivityName() != null ? pfb.getActivityName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbActNameNoAct = pfbActName.endsWith("activity") ? pfbActName.substring(0, pfbActName.length() - 8) : pfbActName;

                    if (lower.equals(pfbFileName) || lower.equals(pfbJavaName) || lower.equals(pfbXmlName) || lower.equals(pfbActName)
                            || normalized.equals(pfbFileName) || normalized.equals(pfbJavaName) || normalized.equals(pfbXmlName) || normalized.equals(pfbActName)
                            || normalizedNoAct.equals(pfbFileName) || normalizedNoAct.equals(pfbActNameNoAct)) {
                        return pfb.getJavaName();
                    }
                }

                // 2. Contains match fallback
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb == null) continue;
                    String pfbFileName = pfb.fileName != null ? pfb.fileName.trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbJavaName = pfb.getJavaName() != null ? pfb.getJavaName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbXmlName = pfb.getXmlName() != null ? pfb.getXmlName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                    String pfbActName = pfb.getActivityName() != null ? pfb.getActivityName().trim().toLowerCase(java.util.Locale.ROOT) : "";

                    if (pfbFileName.contains(normalized) || pfbJavaName.contains(normalized) || pfbXmlName.contains(normalized) || pfbActName.contains(normalized)
                            || normalized.contains(pfbFileName) || normalized.contains(pfbActName)) {
                        return pfb.getJavaName();
                    }
                }

                // 3. Check custom views as well
                if (fileManager.d != null) {
                    for (ProjectFileBean pfb : fileManager.d) {
                        if (pfb == null) continue;
                        String pfbFileName = pfb.fileName != null ? pfb.fileName.trim().toLowerCase(java.util.Locale.ROOT) : "";
                        String pfbJavaName = pfb.getJavaName() != null ? pfb.getJavaName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                        String pfbXmlName = pfb.getXmlName() != null ? pfb.getXmlName().trim().toLowerCase(java.util.Locale.ROOT) : "";
                        if (lower.equals(pfbFileName) || lower.equals(pfbJavaName) || lower.equals(pfbXmlName)
                                || pfbFileName.contains(normalized) || pfbJavaName.contains(normalized)) {
                            return pfb.getJavaName();
                        }
                    }
                }

                return null;
            }
        }

        if (input == null || input.trim().isEmpty()) {
            return defaultJavaName != null ? defaultJavaName : "MainActivity.java";
        }
        return null;
    }

    /**
     * Legacy resolution fallback for callers that do not pass a default javaName.
     */
    public static String resolveJavaName(String scId, String input) {
        String res = findActivityJavaName(scId, input, null);
        if (res != null) return res;
        if (input == null || input.trim().isEmpty()) return getDefaultJavaName(scId);
        String trimmed = input.trim();
        if (trimmed.endsWith(".java")) return trimmed;
        if (trimmed.endsWith(".xml")) return ProjectFileBean.getJavaName(trimmed.substring(0, trimmed.length() - 4));
        return ProjectFileBean.getJavaName(trimmed);
    }

    /**
     * Returns a comma-separated list of all activity names available in the project.
     */
    public static String getAvailableActivitiesList(String scId) {
        if (scId != null && !scId.trim().isEmpty()) {
            hC fileManager = jC.b(scId);
            if (fileManager != null && fileManager.c != null && !fileManager.c.isEmpty()) {
                List<String> names = new ArrayList<>();
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb != null) names.add(pfb.getJavaName());
                }
                return String.join(", ", names);
            }
        }
        return "MainActivity.java";
    }

    /**
     * Returns the XML layout file name (e.g. "main.xml") corresponding to the given activity javaName or alias.
     */
    public static String getXmlNameForActivity(String scId, String rawJavaName) {
        if (rawJavaName == null || rawJavaName.trim().isEmpty()) {
            return "main.xml";
        }
        String trimmed = rawJavaName.trim();
        if (trimmed.endsWith(".xml")) {
            return trimmed;
        }
        String canonJava = resolveJavaName(scId, trimmed);
        if (scId != null && !scId.trim().isEmpty()) {
            hC fileManager = jC.b(scId);
            if (fileManager != null && fileManager.c != null) {
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb != null && (canonJava.equalsIgnoreCase(pfb.getJavaName())
                            || trimmed.equalsIgnoreCase(pfb.fileName)
                            || trimmed.equalsIgnoreCase(pfb.getActivityName()))) {
                        return pfb.getXmlName();
                    }
                }
            }
        }
        String base = canonJava;
        if (base.endsWith(".java")) base = base.substring(0, base.length() - 5);
        if (base.endsWith("Activity")) base = base.substring(0, base.length() - 8);
        if (base.startsWith("Activity")) base = base.substring(8);
        String lowerBase = base.toLowerCase();
        if (lowerBase.isEmpty()) lowerBase = "main";
        return lowerBase + ".xml";
    }

    /**
     * Validates a function or identifier name against Java syntax rules, reserved keywords,
     * generated activity methods, and existing project identifiers.
     *
     * @return null if valid, or an error description string if invalid.
     */
    public static String validateName(Context context, String scId, String javaName, String name) {
        if (name == null || name.trim().isEmpty()) {
            return "Name cannot be empty.";
        }
        String trimmed = name.trim();
        if (trimmed.length() > 100) {
            return "Name length must be between 1 and 100 characters.";
        }
        if (!Character.isLetter(trimmed.charAt(0))) {
            return "Name '" + trimmed + "' must start with a letter.";
        }
        if (!trimmed.matches("^[a-zA-Z][a-zA-Z0-9_]*$")) {
            return "Name '" + trimmed + "' can only contain letters, numbers, and underscores.";
        }

        if (RESERVED_LITERALS.contains(trimmed)) {
            return "Name '" + trimmed + "' is a reserved literal value.";
        }

        if (JAVA_KEYWORDS.contains(trimmed)) {
            return "Name '" + trimmed + "' is a Java reserved keyword.";
        }

        String lower = trimmed.toLowerCase();

        if (GENERATED_METHOD_NAMES.contains(lower)) {
            return "Name '" + trimmed + "' collides with a generated activity method name.";
        }

        if (scId != null && !scId.trim().isEmpty()) {
            eC dataManager = jC.a(scId);
            hC fileManager = jC.b(scId);

            if (fileManager != null) {
                ProjectFileBean targetPfb = fileManager.a(javaName);
                if (targetPfb == null) {
                    return "Error: Unknown activity '" + javaName + "'. Available activities: " + getAvailableActivitiesList(scId);
                }
                if (dataManager != null) {
                    ArrayList<String> takenNames = dataManager.a(targetPfb);
                    if (takenNames != null) {
                        for (String taken : takenNames) {
                            if (lower.equals(taken.toLowerCase())) {
                                return "Name '" + trimmed + "' conflicts with an existing variable, list, component, function, or view ID in " + javaName + ".";
                            }
                        }
                    }
                }
            }
        }

        return null;
    }

    /**
     * Auto-generates a unique valid name (for variables, lists, functions, or activities)
     * and checks against existing identifiers or activities to guarantee no collisions.
     */
    public static String generateUniqueName(String scId, String javaName, String basePrefix, boolean isActivity) {
        if (basePrefix == null || basePrefix.trim().isEmpty()) {
            basePrefix = "item";
        }
        basePrefix = basePrefix.trim();

        if (isActivity) {
            hC fileManager = jC.b(scId);
            if (fileManager == null) return basePrefix;

            Set<String> taken = new HashSet<>();
            if (fileManager.c != null) {
                for (ProjectFileBean pfb : fileManager.c) {
                    if (pfb != null) {
                        if (pfb.fileName != null) taken.add(pfb.fileName.toLowerCase());
                        if (pfb.getActivityName() != null) taken.add(pfb.getActivityName().toLowerCase());
                    }
                }
            }
            if (fileManager.a != null) {
                for (String fname : fileManager.a) {
                    if (fname != null) {
                        String clean = fname.endsWith(".java") ? fname.substring(0, fname.length() - 5) : fname;
                        if (clean.endsWith(".xml")) clean = clean.substring(0, clean.length() - 4);
                        taken.add(clean.toLowerCase());
                    }
                }
            }

            String candidate = basePrefix;
            if (!taken.contains(candidate.toLowerCase())) {
                return candidate;
            }

            int counter = 2;
            while (true) {
                candidate = basePrefix + counter;
                if (!taken.contains(candidate.toLowerCase())) {
                    return candidate;
                }
                counter++;
            }
        } else {
            eC dataManager = jC.a(scId);
            if (dataManager == null) return basePrefix;

            hC fileManager = jC.b(scId);
            ProjectFileBean targetPfb = fileManager != null ? fileManager.a(javaName) : null;
            ArrayList<String> takenNames = dataManager.a(targetPfb);
            Set<String> taken = new HashSet<>();
            if (takenNames != null) {
                for (String t : takenNames) {
                    if (t != null) taken.add(t.toLowerCase());
                }
            }

            String candidate = basePrefix;
            if (!taken.contains(candidate.toLowerCase())) {
                return candidate;
            }

            int counter = 2;
            while (true) {
                candidate = basePrefix + counter;
                if (!taken.contains(candidate.toLowerCase())) {
                    return candidate;
                }
                counter++;
            }
        }
    }

    /**
    /**
     * Reads and returns project structure details as a formatted string.
     */
    public static String getProjectStructureSummary(String scId, String rawJavaName) {
        return getProjectStructureSummary(scId, rawJavaName, "summary");
    }

    public static String getProjectStructureSummary(String scId, String rawJavaName, String category) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        hC fileManager = jC.b(scId);

        String cat = (category != null ? category.trim().toLowerCase(java.util.Locale.ROOT) : "summary");
        if (cat.isEmpty()) cat = "summary";

        StringBuilder sb = new StringBuilder();

        switch (cat) {
            case "views":
            case "view": {
                String xmlName = getXmlNameForActivity(scId, javaName);
                ArrayList<ViewBean> views = dataManager != null ? dataManager.d(xmlName) : null;
                sb.append("=== Views in ").append(xmlName).append(" (Total: ").append(views != null ? views.size() : 0).append(") ===\n");
                if (views != null && !views.isEmpty()) {
                    for (int i = 0; i < views.size(); i++) {
                        ViewBean vb = views.get(i);
                        if (vb != null) {
                            sb.append(i + 1).append(". ").append(vb.id).append(" (").append(ViewBean.getViewTypeName(vb.type)).append(")\n");
                        }
                    }
                } else {
                    sb.append("No views found.\n");
                }
                return sb.toString().trim();
            }

            case "components":
            case "component": {
                ArrayList<ComponentBean> components = dataManager != null ? dataManager.e(javaName) : null;
                sb.append("=== Components in ").append(javaName).append(" (Total: ").append(components != null ? components.size() : 0).append(") ===\n");
                if (components != null && !components.isEmpty()) {
                    for (int i = 0; i < components.size(); i++) {
                        ComponentBean cb = components.get(i);
                        if (cb != null) {
                            sb.append(i + 1).append(". ").append(cb.componentId).append(" (").append(ComponentBean.getComponentTypeName(cb.type)).append(")\n");
                        }
                    }
                } else {
                    sb.append("No components found.\n");
                }
                return sb.toString().trim();
            }

            case "events":
            case "event": {
                ArrayList<EventBean> events = dataManager != null ? dataManager.g(javaName) : null;
                sb.append("=== Registered Events in ").append(javaName).append(" (Total: ").append(events != null ? events.size() : 0).append(") ===\n");
                if (events != null && !events.isEmpty()) {
                    for (int i = 0; i < events.size(); i++) {
                        EventBean eb = events.get(i);
                        if (eb != null) {
                            sb.append(i + 1).append(". ").append(eb.getEventKey()).append(" (").append(EventBean.getEventTypeName(eb.eventType)).append(")\n");
                        }
                    }
                } else {
                    sb.append("No registered events found.\n");
                }
                return sb.toString().trim();
            }

            case "more_blocks":
            case "moreblocks":
            case "moreblock": {
                ArrayList<Pair<String, String>> mbs = dataManager != null ? dataManager.i(javaName) : null;
                sb.append("=== More Blocks in ").append(javaName).append(" (Total: ").append(mbs != null ? mbs.size() : 0).append(") ===\n");
                if (mbs != null && !mbs.isEmpty()) {
                    for (int i = 0; i < mbs.size(); i++) {
                        Pair<String, String> p = mbs.get(i);
                        if (p != null && p.first != null) {
                            String mbNameClean = ReturnMoreblockManager.getMbName(p.first);
                            sb.append(i + 1).append(". _").append(mbNameClean).append(" (spec: ").append(p.second).append(")\n");
                        }
                    }
                } else {
                    sb.append("No More Blocks found.\n");
                }
                return sb.toString().trim();
            }

            case "variables":
            case "vars":
            case "variable": {
                ArrayList<Pair<Integer, String>> vars = dataManager != null ? dataManager.k(javaName) : null;
                sb.append("=== Variables in ").append(javaName).append(" (Total: ").append(vars != null ? vars.size() : 0).append(") ===\n");
                if (vars != null && !vars.isEmpty()) {
                    for (int i = 0; i < vars.size(); i++) {
                        Pair<Integer, String> p = vars.get(i);
                        if (p != null) {
                            String typeName = switch (p.first) {
                                case 0 -> "boolean";
                                case 1 -> "number";
                                case 2 -> "String";
                                case 3 -> "Map";
                                default -> "unknown";
                            };
                            sb.append(i + 1).append(". ").append(p.second).append(" (").append(typeName).append(")\n");
                        }
                    }
                } else {
                    sb.append("No variables found.\n");
                }
                return sb.toString().trim();
            }

            case "lists":
            case "list": {
                ArrayList<Pair<Integer, String>> lists = dataManager != null ? dataManager.j(javaName) : null;
                sb.append("=== Lists in ").append(javaName).append(" (Total: ").append(lists != null ? lists.size() : 0).append(") ===\n");
                if (lists != null && !lists.isEmpty()) {
                    for (int i = 0; i < lists.size(); i++) {
                        Pair<Integer, String> p = lists.get(i);
                        if (p != null) {
                            String typeName = switch (p.first) {
                                case 1 -> "ListInt";
                                case 2 -> "ListString";
                                case 3 -> "ListMap";
                                default -> "unknown";
                            };
                            sb.append(i + 1).append(". ").append(p.second).append(" (").append(typeName).append(")\n");
                        }
                    }
                } else {
                    sb.append("No lists found.\n");
                }
                return sb.toString().trim();
            }

            case "activities":
            case "activity": {
                sb.append("=== Activities & Custom Views ===\n");
                if (fileManager != null) {
                    sb.append("Activities: ");
                    if (fileManager.c != null && !fileManager.c.isEmpty()) {
                        List<String> actList = new ArrayList<>();
                        for (ProjectFileBean pfb : fileManager.c) {
                            if (pfb != null) actList.add(pfb.getJavaName());
                        }
                        sb.append(String.join(", ", actList));
                    } else {
                        sb.append("none");
                    }
                    sb.append("\nCustom Views: ");
                    if (fileManager.d != null && !fileManager.d.isEmpty()) {
                        List<String> cvList = new ArrayList<>();
                        for (ProjectFileBean pfb : fileManager.d) {
                            if (pfb != null) cvList.add(pfb.getJavaName());
                        }
                        sb.append(String.join(", ", cvList));
                    } else {
                        sb.append("none");
                    }
                }
                return sb.toString().trim();
            }

            default:
                break;
        }

        // Default compact summary with limits per section to avoid hitting LLM token limits
        sb.append("=== Project Structure Summary (Target: ").append(javaName).append(") ===\n");
        boolean isViewBindingEnabled = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                new mod.hey.studios.project.ProjectSettings(scId).getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
        );
        sb.append("View Binding: ").append(isViewBindingEnabled ? "ENABLED (Reference UI views in code/events as 'binding.viewId' or 'binding.Drawer')" : "DISABLED (Reference UI views directly / findViewById)").append("\n");

        if (fileManager != null) {
            sb.append("Activities: ");
            if (fileManager.c != null && !fileManager.c.isEmpty()) {
                List<String> actList = new ArrayList<>();
                int max = Math.min(fileManager.c.size(), 8);
                for (int i = 0; i < max; i++) {
                    ProjectFileBean pfb = fileManager.c.get(i);
                    if (pfb != null) actList.add(pfb.getJavaName());
                }
                sb.append(String.join(", ", actList));
                if (fileManager.c.size() > max) {
                    sb.append(" (+").append(fileManager.c.size() - max).append(" more)");
                }
            } else {
                sb.append("none");
            }

            sb.append("\nCustom Views: ");
            if (fileManager.d != null && !fileManager.d.isEmpty()) {
                List<String> cvList = new ArrayList<>();
                int max = Math.min(fileManager.d.size(), 8);
                for (int i = 0; i < max; i++) {
                    ProjectFileBean pfb = fileManager.d.get(i);
                    if (pfb != null) cvList.add(pfb.getJavaName());
                }
                sb.append(String.join(", ", cvList));
                if (fileManager.d.size() > max) {
                    sb.append(" (+").append(fileManager.d.size() - max).append(" more)");
                }
            } else {
                sb.append("none");
            }
            sb.append("\n");
        }

        if (dataManager != null) {
            String xmlName = getXmlNameForActivity(scId, javaName);

            ArrayList<Pair<Integer, String>> vars = dataManager.k(javaName);
            sb.append("Variables (").append(vars != null ? vars.size() : 0).append("): ");
            if (vars != null && !vars.isEmpty()) {
                List<String> varStrings = new ArrayList<>();
                int max = Math.min(vars.size(), 10);
                for (int i = 0; i < max; i++) {
                    Pair<Integer, String> p = vars.get(i);
                    String typeName = switch (p.first) {
                        case 0 -> "boolean";
                        case 1 -> "number";
                        case 2 -> "String";
                        case 3 -> "Map";
                        default -> "unknown";
                    };
                    varStrings.add(p.second + " (" + typeName + ")");
                }
                sb.append(String.join(", ", varStrings));
                if (vars.size() > max) {
                    sb.append(" (+").append(vars.size() - max).append(" more)");
                }
            } else {
                sb.append("none");
            }

            ArrayList<Pair<Integer, String>> lists = dataManager.j(javaName);
            sb.append("\nLists (").append(lists != null ? lists.size() : 0).append("): ");
            if (lists != null && !lists.isEmpty()) {
                List<String> listStrings = new ArrayList<>();
                int max = Math.min(lists.size(), 10);
                for (int i = 0; i < max; i++) {
                    Pair<Integer, String> p = lists.get(i);
                    String typeName = switch (p.first) {
                        case 1 -> "ListInt";
                        case 2 -> "ListString";
                        case 3 -> "ListMap";
                        default -> "unknown";
                    };
                    listStrings.add(p.second + " (" + typeName + ")");
                }
                sb.append(String.join(", ", listStrings));
                if (lists.size() > max) {
                    sb.append(" (+").append(lists.size() - max).append(" more)");
                }
            } else {
                sb.append("none");
            }

            ArrayList<Pair<String, String>> mbs = dataManager.i(javaName);
            sb.append("\nMore Blocks (").append(mbs != null ? mbs.size() : 0).append("): ");
            if (mbs != null && !mbs.isEmpty()) {
                List<String> mbStrings = new ArrayList<>();
                int max = Math.min(mbs.size(), 8);
                for (int i = 0; i < max; i++) {
                    Pair<String, String> p = mbs.get(i);
                    if (p == null || p.first == null) continue;
                    String mbNameClean = ReturnMoreblockManager.getMbName(p.first);
                    mbStrings.add("_" + mbNameClean);
                }
                sb.append(String.join(", ", mbStrings));
                if (mbs.size() > max) {
                    sb.append(" (+").append(mbs.size() - max).append(" more, use category='more_blocks')");
                }
            } else {
                sb.append("none");
            }

            ArrayList<EventBean> events = dataManager.g(javaName);
            sb.append("\nRegistered Events (").append(events != null ? events.size() : 0).append("): ");
            if (events != null && !events.isEmpty()) {
                List<String> evStrings = new ArrayList<>();
                int max = Math.min(events.size(), 10);
                for (int i = 0; i < max; i++) {
                    EventBean eb = events.get(i);
                    if (eb != null) {
                        evStrings.add(eb.getEventKey());
                    }
                }
                sb.append(String.join(", ", evStrings));
                if (events.size() > max) {
                    sb.append(" (+").append(events.size() - max).append(" more, use category='events')");
                }
            } else {
                sb.append("none");
            }

            ArrayList<ComponentBean> components = dataManager.e(javaName);
            sb.append("\nComponents (").append(components != null ? components.size() : 0).append("): ");
            if (components != null && !components.isEmpty()) {
                List<String> compStrings = new ArrayList<>();
                int max = Math.min(components.size(), 10);
                for (int i = 0; i < max; i++) {
                    ComponentBean cb = components.get(i);
                    if (cb != null) {
                        compStrings.add(cb.componentId + " (" + ComponentBean.getComponentTypeName(cb.type) + ")");
                    }
                }
                sb.append(String.join(", ", compStrings));
                if (components.size() > max) {
                    sb.append(" (+").append(components.size() - max).append(" more, use category='components')");
                }
            } else {
                sb.append("none");
            }

            ArrayList<ViewBean> views = dataManager.d(xmlName);
            sb.append("\nViews in Layout ").append(xmlName).append(" (").append(views != null ? views.size() : 0).append("): ");
            if (views != null && !views.isEmpty()) {
                List<String> viewStrings = new ArrayList<>();
                int max = Math.min(views.size(), 15);
                for (int i = 0; i < max; i++) {
                    ViewBean vb = views.get(i);
                    if (vb != null) {
                        viewStrings.add(vb.id + " (" + ViewBean.getViewTypeName(vb.type) + ")");
                    }
                }
                sb.append(String.join(", ", viewStrings));
                if (views.size() > max) {
                    sb.append(" (+").append(views.size() - max).append(" more, use category='views')");
                }
            } else {
                sb.append("none");
            }
        }

        return sb.toString();
    }

    /**
     * Adds variables to the specified activity. Idempotent.
     */
    public static String addVariables(Context context, String scId, String rawJavaName, JSONArray items) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        if (items == null || items.length() == 0) {
            return "Error: No variable items provided.";
        }

        List<String> added = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        synchronized (dataManager) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;

                String varName = item.optString("name", "").trim();
                if (varName.isEmpty()) {
                    varName = generateUniqueName(scId, javaName, "var", false);
                }
                String typeStr = item.optString("type", "").trim().toLowerCase();

                int typeInt;
                switch (typeStr) {
                    case "boolean", "bool" -> typeInt = 0;
                    case "number", "double", "int", "integer" -> typeInt = 1;
                    case "string", "str" -> typeInt = 2;
                    case "map" -> typeInt = 3;
                    default -> {
                        errors.add(varName + ": Unknown variable type '" + typeStr + "'. Valid types: boolean, number, string, map.");
                        continue;
                    }
                }

                if (dataManager.f(javaName, typeInt, varName)) {
                    existing.add(varName);
                    continue;
                }

                String err = validateName(context, scId, javaName, varName);
                if (err != null) {
                    errors.add(varName + ": " + err);
                    continue;
                }

                dataManager.c(javaName, typeInt, varName);
                added.add(varName + " (" + typeStr + ")");
            }

            dataManager.k();
        }

        StringBuilder res = new StringBuilder();
        if (!added.isEmpty()) {
            res.append("Successfully added variables: ").append(String.join(", ", added)).append(". ");
        }
        if (!existing.isEmpty()) {
            res.append("Variables already exist (skipped): ").append(String.join(", ", existing)).append(". ");
        }
        if (!errors.isEmpty()) {
            res.append("Failed items: ").append(String.join("; ", errors)).append(".");
        }
        return res.toString();
    }

    /**
     * Adds lists to the specified activity. Idempotent.
     */
    public static String addLists(Context context, String scId, String rawJavaName, JSONArray items) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        if (items == null || items.length() == 0) {
            return "Error: No list items provided.";
        }

        List<String> added = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        synchronized (dataManager) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;

                String listName = item.optString("name", "").trim();
                if (listName.isEmpty()) {
                    listName = generateUniqueName(scId, javaName, "list", false);
                }
                String typeStr = item.optString("type", "").trim().toLowerCase();

                int typeInt;
                switch (typeStr) {
                    case "number", "double", "int", "integer" -> typeInt = 1;
                    case "string", "str" -> typeInt = 2;
                    case "map" -> typeInt = 3;
                    default -> {
                        errors.add(listName + ": Unknown list type '" + typeStr + "'. Valid types: number, string, map.");
                        continue;
                    }
                }

                if (dataManager.e(javaName, typeInt, listName)) {
                    existing.add(listName);
                    continue;
                }

                String err = validateName(context, scId, javaName, listName);
                if (err != null) {
                    errors.add(listName + ": " + err);
                    continue;
                }

                dataManager.b(javaName, typeInt, listName);
                added.add(listName + " (" + typeStr + ")");
            }

            dataManager.k();
        }

        StringBuilder res = new StringBuilder();
        if (!added.isEmpty()) {
            res.append("Successfully added lists: ").append(String.join(", ", added)).append(". ");
        }
        if (!existing.isEmpty()) {
            res.append("Lists already exist (skipped): ").append(String.join(", ", existing)).append(". ");
        }
        if (!errors.isEmpty()) {
            res.append("Failed items: ").append(String.join("; ", errors)).append(".");
        }
        return res.toString();
    }

    private static List<String> extractNamesFromInput(Object input) {
        List<String> result = new ArrayList<>();
        if (input == null) return result;
        if (input instanceof JSONArray arr) {
            for (int i = 0; i < arr.length(); i++) {
                Object obj = arr.opt(i);
                if (obj instanceof JSONObject jsonObj) {
                    String name = jsonObj.optString("name", jsonObj.optString("variableName", jsonObj.optString("listName", ""))).trim();
                    if (!name.isEmpty()) result.add(name);
                } else if (obj != null) {
                    String name = obj.toString().trim();
                    if (!name.isEmpty()) result.add(name);
                }
            }
        } else if (input instanceof String str) {
            for (String s : str.split(",")) {
                String name = s.trim();
                if (!name.isEmpty()) result.add(name);
            }
        }
        return result;
    }

    /**
     * Removes variables from the specified activity by name.
     */
    public static String removeVariables(Context context, String scId, String rawJavaName, Object itemsOrNames) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        List<String> namesToRemove = extractNamesFromInput(itemsOrNames);
        if (namesToRemove.isEmpty()) {
            return "Error: No variable names provided to remove.";
        }

        List<String> removed = new ArrayList<>();
        List<String> notFound = new ArrayList<>();

        synchronized (dataManager) {
            ArrayList<Pair<Integer, String>> currentVars = dataManager.k(javaName);
            Set<String> existingVarNames = new HashSet<>();
            if (currentVars != null) {
                for (Pair<Integer, String> pair : currentVars) {
                    if (pair != null && pair.second != null) {
                        existingVarNames.add(pair.second);
                    }
                }
            }

            for (String varName : namesToRemove) {
                if (existingVarNames.contains(varName)) {
                    dataManager.p(javaName, varName);
                    removed.add(varName);
                } else {
                    notFound.add(varName);
                }
            }

            if (!removed.isEmpty()) {
                dataManager.k();
            }
        }

        StringBuilder res = new StringBuilder();
        if (!removed.isEmpty()) {
            res.append("Successfully removed variables from ").append(javaName).append(": ").append(String.join(", ", removed)).append(". ");
        }
        if (!notFound.isEmpty()) {
            res.append("Variables not found in ").append(javaName).append(" (skipped): ").append(String.join(", ", notFound)).append(".");
        }
        return res.toString();
    }

    /**
     * Removes lists from the specified activity by name.
     */
    public static String removeLists(Context context, String scId, String rawJavaName, Object itemsOrNames) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        List<String> namesToRemove = extractNamesFromInput(itemsOrNames);
        if (namesToRemove.isEmpty()) {
            return "Error: No list names provided to remove.";
        }

        List<String> removed = new ArrayList<>();
        List<String> notFound = new ArrayList<>();

        synchronized (dataManager) {
            ArrayList<Pair<Integer, String>> currentLists = dataManager.j(javaName);
            Set<String> existingListNames = new HashSet<>();
            if (currentLists != null) {
                for (Pair<Integer, String> pair : currentLists) {
                    if (pair != null && pair.second != null) {
                        existingListNames.add(pair.second);
                    }
                }
            }

            for (String listName : namesToRemove) {
                if (existingListNames.contains(listName)) {
                    dataManager.o(javaName, listName);
                    removed.add(listName);
                } else {
                    notFound.add(listName);
                }
            }

            if (!removed.isEmpty()) {
                dataManager.k();
            }
        }

        StringBuilder res = new StringBuilder();
        if (!removed.isEmpty()) {
            res.append("Successfully removed lists from ").append(javaName).append(": ").append(String.join(", ", removed)).append(". ");
        }
        if (!notFound.isEmpty()) {
            res.append("Lists not found in ").append(javaName).append(" (skipped): ").append(String.join(", ", notFound)).append(".");
        }
        return res.toString();
    }

    public static String addMoreBlock(Context context, String scId, String rawJavaName, String name, JSONArray params, String returnType, String bodyJava) {
        return addMoreBlock(context, scId, rawJavaName, name, params, returnType, bodyJava, false, null);
    }

    /**
     * Adds a custom function (More Block) to the activity.
     */
    public static String addMoreBlock(Context context, String scId, String rawJavaName, String name, JSONArray params, String returnType, String bodyJava, boolean allowEmptyOnBodyError, SkAssistantFragment fragment) {
        JSONObject resJson = new JSONObject();
        JSONArray warnings = new JSONArray();

        String defaultJava = (fragment != null && fragment.projectFile != null) ? fragment.projectFile.getJavaName() : getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            try {
                resJson.put("ok", false);
                resJson.put("error", "Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId));
            } catch (Exception ignored) {}
            return resJson.toString();
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            try {
                resJson.put("ok", false);
                resJson.put("error", "Project data manager not found for scId: " + scId);
            } catch (Exception ignored) {}
            return resJson.toString();
        }

        String funcName = name != null ? name.trim() : "";
        if (funcName.startsWith("_")) {
            funcName = funcName.substring(1).trim();
        }
        if (funcName.isEmpty()) {
            funcName = generateUniqueName(scId, javaName, "myFunction", false);
        }
        String err = validateName(context, scId, javaName, funcName);
        if (err != null) {
            try {
                resJson.put("ok", false);
                resJson.put("error", "Error validating function name: " + err);
            } catch (Exception ignored) {}
            return resJson.toString();
        }

        String rTypeLower = returnType != null ? returnType.trim().toLowerCase() : "void";
        String returnTypeEncoded;

        if (rTypeLower.isEmpty() || "void".equals(rTypeLower) || " ".equals(rTypeLower)) {
            returnTypeEncoded = "";
        } else if ("string".equals(rTypeLower) || "str".equals(rTypeLower) || "s".equals(rTypeLower)) {
            returnTypeEncoded = "[String]";
        } else if ("number".equals(rTypeLower) || "double".equals(rTypeLower) || "int".equals(rTypeLower) || "integer".equals(rTypeLower) || "d".equals(rTypeLower)) {
            returnTypeEncoded = "[double]";
        } else if ("boolean".equals(rTypeLower) || "bool".equals(rTypeLower) || "b".equals(rTypeLower)) {
            returnTypeEncoded = "[boolean]";
        } else if ("map".equals(rTypeLower) || "a|map".equals(rTypeLower)) {
            returnTypeEncoded = "[a|Map]";
        } else if ("list string".equals(rTypeLower) || "liststring".equals(rTypeLower) || "l|list string".equals(rTypeLower)) {
            returnTypeEncoded = "[l|List String]";
        } else if ("list map".equals(rTypeLower) || "listmap".equals(rTypeLower) || "l|list map".equals(rTypeLower)) {
            returnTypeEncoded = "[l|List Map]";
        } else if ("view".equals(rTypeLower) || "v|view".equals(rTypeLower)) {
            returnTypeEncoded = "[v|View]";
        } else {
            try {
                resJson.put("ok", false);
                resJson.put("error", "Error: Unknown return type '" + returnType + "'. Valid types: void, string, double, boolean, map, list string, list map, view.");
            } catch (Exception ignored) {}
            return resJson.toString();
        }

        if (!returnTypeEncoded.isEmpty() && (bodyJava == null || bodyJava.trim().isEmpty())) {
            try {
                resJson.put("ok", false);
                resJson.put("error", "Supply a Java body for a More Block with a return type.");
            } catch (Exception ignored) {}
            return resJson.toString();
        }

        StringBuilder specBuilder = new StringBuilder(funcName).append(returnTypeEncoded);
        Set<String> seenParams = new HashSet<>();

        if (params != null && params.length() > 0) {
            for (int i = 0; i < params.length(); i++) {
                String pName;
                String pType;

                Object item = params.opt(i);
                if (item instanceof JSONObject pObj) {
                    pName = pObj.optString("name", "").trim();
                    pType = pObj.optString("type", "string").trim().toLowerCase();
                } else if (item instanceof String strItem) {
                    pName = strItem.trim();
                    pType = "string";
                } else {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Invalid parameter item at index " + i + ": expected parameter object or string name.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                if (pName.isEmpty() || !pName.matches("^[a-zA-Z][a-zA-Z0-9_]*$")) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Invalid parameter name '" + pName + "' at index " + i + ". Must start with a letter and contain only alphanumeric characters or underscores.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                if (RESERVED_LITERALS.contains(pName)) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Parameter name '" + pName + "' is a reserved literal value.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                if (JAVA_KEYWORDS.contains(pName)) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Parameter name '" + pName + "' is a Java reserved keyword.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                if (pName.equalsIgnoreCase(funcName)) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Parameter name '" + pName + "' cannot be equal to the function name.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                String pLower = pName.toLowerCase();
                if (seenParams.contains(pLower)) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Duplicate parameter name '" + pName + "' in function definition.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }
                seenParams.add(pLower);

                String pToken = switch (pType) {
                    case "boolean", "bool" -> "%b." + pName;
                    case "number", "double", "int", "integer", "d" -> "%d." + pName;
                    case "string", "str", "s" -> "%s." + pName;
                    case "map" -> "%m.varMap." + pName;
                    case "list string", "liststring" -> "%m.listStr." + pName;
                    case "list map", "listmap" -> "%m.listMap." + pName;
                    case "view" -> "%m.view." + pName;
                    default -> null;
                };

                if (pToken == null) {
                    try {
                        resJson.put("ok", false);
                        resJson.put("error", "Error: Unknown parameter type '" + pType + "' for parameter '" + pName + "'. Valid types: string, number, boolean, map, list string, list map, view.");
                    } catch (Exception ignored) {}
                    return resJson.toString();
                }

                specBuilder.append(" ").append(pToken);
            }
        }

        String spec = specBuilder.toString();
        String bodyKeyBase = funcName + returnTypeEncoded;

        synchronized (dataManager) {
            ArrayList<Pair<String, String>> existingMbs = dataManager.i(javaName);
            if (existingMbs != null) {
                for (Pair<String, String> mb : existingMbs) {
                    if (mb != null && mb.first != null) {
                        String existingName = ReturnMoreblockManager.getMbName(mb.first);
                        if (funcName.equalsIgnoreCase(existingName)) {
                            try {
                                resJson.put("ok", false);
                                resJson.put("error", "More block '" + funcName + "' already exists in " + javaName + ".");
                            } catch (Exception ignored) {}
                            return resJson.toString();
                        }
                    }
                }
            }

            String blockKey = bodyKeyBase + "_moreBlock";
            ArrayList<BlockBean> initialBlocks = new ArrayList<>();

            String bodyError = null;
            int convertedCount = 0;

            if (bodyJava != null && !bodyJava.trim().isEmpty()) {
                try {
                    var parser = new com.github.javaparser.JavaParser(new com.github.javaparser.ParserConfiguration()
                            .setLanguageLevel(com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_17));
                    var parsed = parser.parseBlock("{\n" + bodyJava + "\n}");
                    if (!parsed.isSuccessful()) {
                        throw new IllegalArgumentException(parsed.getProblems().get(0).getMessage());
                    }
                    int paramCount = params != null ? params.length() : 0;
                    int initialBlockId = Math.max(10, paramCount + 1);
                    initialBlocks.add(LogicIrBridge.sourceBlock(initialBlockId, bodyJava));
                    convertedCount = 1;
                } catch (Exception e) {
                    bodyError = e.getMessage();
                }

                if (bodyError != null) {
                    Log.w(TAG, "bodyJava processing failed for More Block '" + funcName + "': " + bodyError);
                    if (!allowEmptyOnBodyError || !returnTypeEncoded.isEmpty()) {
                        try {
                            resJson.put("ok", false);
                            resJson.put("error", "Failed to add bodyJava into 'Add source directly' block: " + bodyError);
                        } catch (Exception ignored) {}
                        return resJson.toString();
                    } else {
                        warnings.put("bodyJava failed to apply (" + bodyError + "), created empty function.");
                    }
                }
            }

            dataManager.a(javaName, bodyKeyBase, spec);
            dataManager.a(javaName, blockKey, initialBlocks);
            dataManager.k();

            if (fragment != null && fragment.getActivity() instanceof LogicEditorActivity logicEditorActivity) {
                try {
                    if (logicEditorActivity.M != null && javaName.equals(logicEditorActivity.M.getJavaName())) {
                        logicEditorActivity.a(8, 0xff8a55d7);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Failed to refresh open LogicEditorActivity palette", e);
                }
            }

            try {
                resJson.put("ok", true);
                resJson.put("name", funcName);
                resJson.put("spec", spec);
                resJson.put("eventKey", blockKey);
                resJson.put("javaName", javaName);
                resJson.put("javaMethodName", "_" + funcName);
                resJson.put("note", "IMPORTANT: When calling this More Block in Java code (e.g. in add_source_code or event handlers), use '_" + funcName + "(...)'. Always prefix More Block method calls with '_' in Java.");
                resJson.put("blocksCreated", convertedCount + 1);
                resJson.put("warnings", warnings);
            } catch (Exception ignored) {}

            return resJson.toString();
        }
    }

    /**
     * Removes a custom function (More Block) from the specified activity by name.
     */
    public static String removeMoreBlock(Context context, String scId, String rawJavaName, String rawMbName) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        if (rawMbName == null || rawMbName.trim().isEmpty()) {
            return "Error: More Block name is required.";
        }

        String targetClean = rawMbName.startsWith("_") ? rawMbName.substring(1).trim() : rawMbName.trim();
        if (targetClean.isEmpty()) {
            return "Error: Invalid More Block name.";
        }

        String matchedRawMbName = null;
        synchronized (dataManager) {
            ArrayList<Pair<String, String>> existingMbs = dataManager.i(javaName);
            if (existingMbs != null) {
                for (Pair<String, String> mb : existingMbs) {
                    if (mb == null || mb.first == null) continue;
                    String rawName = mb.first;
                    String cleanName = ReturnMoreblockManager.getMbName(rawName);
                    if (rawName.equalsIgnoreCase(targetClean)
                            || cleanName.equalsIgnoreCase(targetClean)
                            || ("_" + cleanName).equalsIgnoreCase(targetClean)) {
                        matchedRawMbName = rawName;
                        break;
                    }
                }
            }

            if (matchedRawMbName == null) {
                return "Error: More Block '" + rawMbName + "' not found in " + javaName + ".";
            }

            dataManager.n(javaName, matchedRawMbName);
            dataManager.k();
        }

        return "Successfully removed More Block '" + ReturnMoreblockManager.getMbName(matchedRawMbName) + "' from " + javaName + ".";
    }

    public static String registerEvent(Context context, String scId, String rawJavaName, String targetKind, String targetId, String eventName) {
        String defaultJava = getDefaultJavaName(scId);
        String javaName = findActivityJavaName(scId, rawJavaName, defaultJava);
        if (javaName == null) {
            return "Error: Unknown activity '" + rawJavaName + "'. Available activities: " + getAvailableActivitiesList(scId);
        }

        eC dataManager = jC.a(scId);
        if (dataManager == null) {
            return "Error: Project data manager not found for scId: " + scId;
        }

        if (eventName == null || eventName.trim().isEmpty()) {
            return "Error: eventName cannot be empty.";
        }

        String target = targetId != null ? targetId.trim() : "";
        String evName = eventName.trim();
        String kind = targetKind != null ? targetKind.trim().toLowerCase() : "";

        if (kind.isEmpty()) {
            boolean isComp = false;
            ArrayList<ComponentBean> comps = dataManager.e(javaName);
            if (comps != null) {
                for (ComponentBean cb : comps) {
                    if (cb != null && target.equalsIgnoreCase(cb.componentId)) {
                        isComp = true;
                        break;
                    }
                }
            }
            if (!isComp && LogicIrBridge.isKnownComponentEvent(evName)) {
                isComp = true;
            }
            kind = isComp ? "component" : "view";
        }

        synchronized (dataManager) {
            boolean registered = LogicIrBridge.ensureEventRegistered(dataManager, javaName, kind, target, evName);

            if (!registered) {
                return "Error: Failed to register event for target '" + target + "' (" + kind + ") and event '" + evName + "'. Please verify that target exists and event name is valid.";
            }

            dataManager.k();
            String eventKey = ("activity".equals(kind) && ("onCreate".equalsIgnoreCase(target) || "initializeLogic".equalsIgnoreCase(evName)))
                    ? "onCreate_initializeLogic" : target + "_" + evName;

            return "Event '" + eventKey + "' registered successfully for target '" + target + "'. Use 'eventKey': '" + eventKey + "' when calling APPLY_LOGIC_IR or ADD_BLOCK.";
        }
    }

    public static String createActivity(Context context, String scId, String name, JSONObject options, int orientation, int keyboardSetting, String layoutXml) {
        String canonName = name != null ? name.trim() : "";
        if (canonName.isEmpty()) {
            canonName = generateUniqueName(scId, null, "SubActivity", true);
        }
        if (canonName.endsWith(".java")) {
            canonName = canonName.substring(0, canonName.length() - 5);
        } else if (canonName.endsWith(".xml")) {
            canonName = canonName.substring(0, canonName.length() - 4);
        }

        if (!canonName.matches("^[a-zA-Z][a-zA-Z0-9_]*$")) {
            return "Error: Invalid activity name '" + name + "'. Must start with a letter and contain only alphanumeric characters or underscores.";
        }

        if ("main".equalsIgnoreCase(canonName) || "debug".equalsIgnoreCase(canonName)) {
            return "Error: Activity name '" + canonName + "' is reserved.";
        }

        hC fileManager = jC.b(scId);
        eC dataManager = jC.a(scId);
        if (fileManager == null || dataManager == null) {
            return "Error: Project file manager not available for scId: " + scId;
        }

        String targetXml = canonName + ".xml";

        synchronized (dataManager) {
            synchronized (fileManager) {
                if (fileManager.a != null) {
                    for (String fname : fileManager.a) {
                        if (targetXml.equalsIgnoreCase(fname) || canonName.equalsIgnoreCase(fname)) {
                            return "Error: Activity or layout name '" + canonName + "' already exists in project file list.";
                        }
                    }
                }

                if (fileManager.c != null) {
                    for (ProjectFileBean pfb : fileManager.c) {
                        if (pfb != null && (canonName.equalsIgnoreCase(pfb.fileName) || canonName.equalsIgnoreCase(pfb.getActivityName()) || targetXml.equalsIgnoreCase(pfb.getXmlName()))) {
                            return "Error: Activity '" + canonName + "' (" + pfb.getJavaName() + ") already exists.";
                        }
                    }
                }

                if (fileManager.d != null) {
                    for (ProjectFileBean pfb : fileManager.d) {
                        if (pfb != null && (targetXml.equalsIgnoreCase(pfb.getXmlName()) || canonName.equalsIgnoreCase(pfb.fileName))) {
                            return "Error: Custom view or layout '" + canonName + "' already exists.";
                        }
                    }
                }

                boolean toolbar = options == null || options.optBoolean("toolbar", true);
                boolean fullscreen = options != null && options.optBoolean("fullscreen", false);
                boolean drawer = options != null && options.optBoolean("drawer", false);
                boolean fab = options != null && options.optBoolean("fab", false);

                ProjectFileBean newActivity = new ProjectFileBean(
                        ProjectFileBean.PROJECT_FILE_TYPE_ACTIVITY,
                        canonName,
                        orientation,
                        keyboardSetting,
                        toolbar,
                        fullscreen,
                        fab,
                        drawer
                );

                ProjectFileBean drawerBean = null;

                try {
                    if (fileManager.c == null) {
                        fileManager.c = new ArrayList<>();
                    }
                    fileManager.c.add(newActivity);

                    if (drawer) {
                        drawerBean = new ProjectFileBean(ProjectFileBean.PROJECT_FILE_TYPE_CUSTOM_VIEW, newActivity.getDrawerName());
                        if (fileManager.d == null) {
                            fileManager.d = new ArrayList<>();
                        }
                        if (!fileManager.d.contains(drawerBean)) {
                            fileManager.d.add(drawerBean);
                        }
                    }

                    fileManager.j();
                    fileManager.l();
                    dataManager.a(fileManager);

                    String xmlName = newActivity.getXmlName();
                    if (layoutXml != null && !layoutXml.trim().isEmpty()) {
                        try {
                            SketchwareXmlBridge.applyAiXmlToSketchware(context, scId, xmlName, layoutXml);
                        } catch (Exception e) {
                            Log.w(TAG, "createActivity: Layout XML application failed, injecting default layout", e);
                            injectDefaultLayout(dataManager, xmlName);
                        }
                    } else {
                        injectDefaultLayout(dataManager, xmlName);
                    }

                    dataManager.k();
                    return "Activity '" + newActivity.getJavaName() + "' (" + xmlName + ") created successfully.";
                } catch (Exception e) {
                    Log.e(TAG, "createActivity failed, performing rollback", e);
                    if (fileManager.c != null) {
                        fileManager.c.remove(newActivity);
                    }
                    if (drawer && drawerBean != null && fileManager.d != null) {
                        fileManager.d.remove(drawerBean);
                    }
                    fileManager.j();
                    fileManager.l();
                    dataManager.a(fileManager);
                    return "Error creating activity '" + canonName + "': " + e.getMessage() + ". (Rollback performed).";
                }
            }
        }
    }

    private static void injectDefaultLayout(eC dataManager, String xmlName) {
        ArrayList<ViewBean> views = new ArrayList<>();
        ViewBean rootBean = new ViewBean();
        rootBean.type = ViewBean.VIEW_TYPE_LAYOUT_LINEAR;
        rootBean.parent = "root";
        rootBean.index = 0;
        rootBean.layout.width = -1;
        rootBean.layout.height = -1;
        rootBean.layout.orientation = 1;
        views.add(rootBean);
        dataManager.c.put(xmlName, views);
    }

    /**
     * Reads all current build settings and project settings for the specified project.
     */
    public static String getBuildSettings(String scId) {
        if (scId == null || scId.trim().isEmpty()) {
            return "Error: scId is required.";
        }

        try {
            BuildSettings buildSettings = new BuildSettings(scId);
            ProjectSettings projectSettings = new ProjectSettings(scId);

            JSONObject res = new JSONObject();
            res.put("sc_id", scId);

            // Build Settings
            JSONObject buildConfig = new JSONObject();
            buildConfig.put(BuildSettings.SETTING_DEXER, buildSettings.getValue(BuildSettings.SETTING_DEXER, BuildSettings.SETTING_DEXER_DX));
            buildConfig.put(BuildSettings.SETTING_JAVA_VERSION, buildSettings.getValue(BuildSettings.SETTING_JAVA_VERSION, BuildSettings.SETTING_JAVA_VERSION_1_7));
            buildConfig.put(BuildSettings.SETTING_NO_WARNINGS, buildSettings.getValue(BuildSettings.SETTING_NO_WARNINGS, "true"));
            buildConfig.put(BuildSettings.SETTING_NO_HTTP_LEGACY, buildSettings.getValue(BuildSettings.SETTING_NO_HTTP_LEGACY, "false"));
            buildConfig.put(BuildSettings.SETTING_ENABLE_LOGCAT, buildSettings.getValue(BuildSettings.SETTING_ENABLE_LOGCAT, "true"));
            buildConfig.put(BuildSettings.SETTING_ANDROID_JAR_PATH, buildSettings.getValue(BuildSettings.SETTING_ANDROID_JAR_PATH, ""));
            buildConfig.put(BuildSettings.SETTING_CLASSPATH, buildSettings.getValue(BuildSettings.SETTING_CLASSPATH, ""));
            res.put("build_settings", buildConfig);

            // Project Settings
            JSONObject projectConfig = new JSONObject();
            projectConfig.put(ProjectSettings.SETTING_MINIMUM_SDK_VERSION, projectSettings.getValue(ProjectSettings.SETTING_MINIMUM_SDK_VERSION, "21"));
            projectConfig.put(ProjectSettings.SETTING_TARGET_SDK_VERSION, projectSettings.getValue(ProjectSettings.SETTING_TARGET_SDK_VERSION, "34"));
            projectConfig.put(ProjectSettings.SETTING_ENABLE_VIEWBINDING, projectSettings.getValue(ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false"));
            projectConfig.put(ProjectSettings.SETTING_DISABLE_OLD_METHODS, projectSettings.getValue(ProjectSettings.SETTING_DISABLE_OLD_METHODS, "true"));
            projectConfig.put(ProjectSettings.SETTING_ENABLE_BRIDGELESS_THEMES, projectSettings.getValue(ProjectSettings.SETTING_ENABLE_BRIDGELESS_THEMES, "false"));
            projectConfig.put(ProjectSettings.SETTING_APPLICATION_CLASS, projectSettings.getValue(ProjectSettings.SETTING_APPLICATION_CLASS, ".CoreManager"));
            res.put("project_settings", projectConfig);

            return res.toString(2);
        } catch (Exception e) {
            return "Error reading build settings: " + e.getMessage();
        }
    }

    /**
     * Updates build settings and project settings for the specified project.
     */
    public static String updateBuildSettings(Context context, String scId, JSONObject args) {
        if (scId == null || scId.trim().isEmpty()) {
            return "Error: scId is required.";
        }
        if (args == null) args = new JSONObject();

        try {
            BuildSettings buildSettings = new BuildSettings(scId);
            ProjectSettings projectSettings = new ProjectSettings(scId);

            List<String> updatedKeys = new ArrayList<>();
            List<String> notes = new ArrayList<>();

            // 1. Dexer (D8 or Dx)
            String dexer = args.optString("dexer", args.optString("SETTING_DEXER", "")).trim();
            if (!dexer.isEmpty()) {
                if ("d8".equalsIgnoreCase(dexer)) dexer = BuildSettings.SETTING_DEXER_D8;
                else if ("dx".equalsIgnoreCase(dexer)) dexer = BuildSettings.SETTING_DEXER_DX;

                if (BuildSettings.SETTING_DEXER_D8.equals(dexer) || BuildSettings.SETTING_DEXER_DX.equals(dexer)) {
                    buildSettings.setValue(BuildSettings.SETTING_DEXER, dexer);
                    updatedKeys.add("dexer=" + dexer);
                } else {
                    return "Error: Invalid dexer '" + dexer + "'. Valid options: 'D8' or 'Dx'.";
                }
            }

            // 2. Java Version (1.7, 1.8, 1.9, 10, 11, 17)
            String javaVer = args.optString("javaVersion", args.optString("java_ver", args.optString("java_version", ""))).trim();
            if (!javaVer.isEmpty()) {
                List<String> validVers = Arrays.asList(
                        BuildSettings.SETTING_JAVA_VERSION_1_7,
                        BuildSettings.SETTING_JAVA_VERSION_1_8,
                        BuildSettings.SETTING_JAVA_VERSION_1_9,
                        BuildSettings.SETTING_JAVA_VERSION_10,
                        BuildSettings.SETTING_JAVA_VERSION_11,
                        BuildSettings.SETTING_JAVA_VERSION_17
                );
                if (validVers.contains(javaVer)) {
                    buildSettings.setValue(BuildSettings.SETTING_JAVA_VERSION, javaVer);
                    updatedKeys.add("java_ver=" + javaVer);

                    // If Java 8 or higher is selected, ensure Dexer is set to D8
                    if (!BuildSettings.SETTING_JAVA_VERSION_1_7.equals(javaVer)) {
                        String currentDexer = buildSettings.getValue(BuildSettings.SETTING_DEXER, BuildSettings.SETTING_DEXER_DX);
                        if (!BuildSettings.SETTING_DEXER_D8.equals(currentDexer)) {
                            buildSettings.setValue(BuildSettings.SETTING_DEXER, BuildSettings.SETTING_DEXER_D8);
                            updatedKeys.add("dexer=D8 (auto-enabled for Java " + javaVer + ")");
                            notes.add("Automatically set dexer to D8 required for Java " + javaVer + " desugaring.");
                        }
                    }
                } else {
                    return "Error: Invalid Java version '" + javaVer + "'. Valid versions: 1.7, 1.8, 1.9, 10, 11, 17.";
                }
            }

            // 3. Min SDK Version
            if (args.has("minSdkVersion") || args.has("min_sdk")) {
                String minSdk = args.optString("minSdkVersion", args.optString("min_sdk", "")).trim();
                if (!minSdk.isEmpty()) {
                    projectSettings.setValue(ProjectSettings.SETTING_MINIMUM_SDK_VERSION, minSdk);
                    updatedKeys.add("min_sdk=" + minSdk);
                }
            }

            // 4. Target SDK Version
            if (args.has("targetSdkVersion") || args.has("target_sdk")) {
                String targetSdk = args.optString("targetSdkVersion", args.optString("target_sdk", "")).trim();
                if (!targetSdk.isEmpty()) {
                    projectSettings.setValue(ProjectSettings.SETTING_TARGET_SDK_VERSION, targetSdk);
                    updatedKeys.add("target_sdk=" + targetSdk);
                }
            }

            // 5. View Binding
            if (args.has("enableViewBinding") || args.has("enable_viewbinding")) {
                boolean enableVb = args.optBoolean("enableViewBinding", args.optBoolean("enable_viewbinding", false));
                String vbVal = enableVb ? ProjectSettings.SETTING_GENERIC_VALUE_TRUE : ProjectSettings.SETTING_GENERIC_VALUE_FALSE;
                projectSettings.setValue(ProjectSettings.SETTING_ENABLE_VIEWBINDING, vbVal);
                updatedKeys.add("enable_viewbinding=" + vbVal);
            }

            // 6. Compiler warnings
            if (args.has("noWarnings") || args.has("no_warn")) {
                boolean noWarn = args.optBoolean("noWarnings", args.optBoolean("no_warn", true));
                buildSettings.setValue(BuildSettings.SETTING_NO_WARNINGS, String.valueOf(noWarn));
                updatedKeys.add("no_warn=" + noWarn);
            }

            // 7. No HTTP Legacy
            if (args.has("noHttpLegacy") || args.has("no_http_legacy")) {
                boolean noHttp = args.optBoolean("noHttpLegacy", args.optBoolean("no_http_legacy", false));
                buildSettings.setValue(BuildSettings.SETTING_NO_HTTP_LEGACY, String.valueOf(noHttp));
                updatedKeys.add("no_http_legacy=" + noHttp);
            }

            // 8. Enable Logcat
            if (args.has("enableLogcat") || args.has("enable_logcat")) {
                boolean logcat = args.optBoolean("enableLogcat", args.optBoolean("enable_logcat", true));
                buildSettings.setValue(BuildSettings.SETTING_ENABLE_LOGCAT, String.valueOf(logcat));
                updatedKeys.add("enable_logcat=" + logcat);
            }

            // 9. Android Jar Path
            if (args.has("androidJar") || args.has("android_jar")) {
                String jarPath = args.optString("androidJar", args.optString("android_jar", "")).trim();
                buildSettings.setValue(BuildSettings.SETTING_ANDROID_JAR_PATH, jarPath);
                updatedKeys.add("android_jar=" + jarPath);
            }

            // 10. Classpath
            if (args.has("classpath")) {
                String cp = args.optString("classpath", "").trim();
                buildSettings.setValue(BuildSettings.SETTING_CLASSPATH, cp);
                updatedKeys.add("classpath=" + cp);
            }

            if (updatedKeys.isEmpty()) {
                return "No build settings updated. Supply parameters such as 'dexer' (D8/Dx), 'javaVersion' (1.7, 1.8, 11, 17), 'minSdkVersion', 'targetSdkVersion', or 'enableViewBinding'. Current config:\n" + getBuildSettings(scId);
            }

            JSONObject resJson = new JSONObject();
            resJson.put("sc_id", scId);
            resJson.put("updated", new JSONArray(updatedKeys));
            if (!notes.isEmpty()) {
                resJson.put("notes", new JSONArray(notes));
            }
            resJson.put("current_settings", new JSONObject(getBuildSettings(scId)));
            return resJson.toString(2);
        } catch (Exception e) {
            return "Error updating build settings: " + e.getMessage();
        }
    }
}
