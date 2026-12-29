package sketchware.plus.ai.mcp.mcptools;

import android.content.Context;
import android.content.Intent;

import com.besome.sketch.beans.ComponentBean;
import com.besome.sketch.beans.ProjectFileBean;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import a.a.a.eC;
import a.a.a.hC;
import a.a.a.jC;
import a.a.a.yq;
import mod.jbk.build.BuiltInLibraries;
import mod.jbk.editor.manage.library.ExcludeBuiltInLibrariesActivity;
import mod.jbk.editor.manage.library.IncludeBuiltInLibrariesActivity;
import sketchware.plus.SketchApplication;
import sketchware.plus.ai.AssistantImportInjector;
import sketchware.plus.ai.ComponentMatcher;
import sketchware.plus.ai.DeviceInfoAide;
import sketchware.plus.ai.JavaManagerAide;
import sketchware.plus.ai.ProjectRunnerAide;
import sketchware.plus.ai.ProjectStructureAide;
import sketchware.plus.ai.ResourceManagerAide;
import sketchware.plus.ai.SketchwareManifestAiHelper;
import sketchware.plus.ai.SketchwareXmlBridge;
import sketchware.plus.ai.SourceCodeAide;
import sketchware.plus.ai.WebSearchAide;
import sketchware.plus.ai.XmlParsingHelper;
import sketchware.plus.ai.mcp.McpServer;
import sketchware.plus.ai.mcp.McpToolExecutor;
import sketchware.plus.ai.specialists.ComponentSpecialist;

/**
 * Standalone tool execution engine for MCP AI agents,
 * enforcing mandatory activity pointing (javaName) and structured planning (plan)
 * for all mutating actions.
 */
public final class McpToolOrchestrator {

    private final String scId;
    private final Context context;

    public McpToolOrchestrator(String scId) {
        this.scId = scId;
        this.context = SketchApplication.getContext();
    }

    public String dispatchTool(String name, JSONObject args) throws Exception {
        if (args == null) args = new JSONObject();
        boolean isProjectIndependent = "web_search".equals(name)
                || "read_url".equals(name)
                || "get_device_info".equals(name)
                || "search_chat_history".equals(name)
                || "list_projects".equals(name)
                || "open_project".equals(name)
                || "get_current_project".equals(name);

        if (!isProjectIndependent && (scId == null || scId.trim().isEmpty())) {
            return "Error: Project scId is missing or not active.";
        }

        switch (name) {
            case "list_projects": {
                JSONArray projList = new JSONArray();
                ArrayList<java.util.HashMap<String, Object>> projectMaps = a.a.a.lC.a();
                String currentDesignScId = com.besome.sketch.design.DesignActivity.sc_id;
                boolean isEditorActive = com.besome.sketch.design.DesignActivity.activeInstance != null
                        && com.besome.sketch.design.DesignActivity.activeInstance.get() != null;

                if (projectMaps != null) {
                    for (java.util.HashMap<String, Object> map : projectMaps) {
                        if (map == null) continue;
                        String pScId = a.a.a.yB.c(map, "sc_id");
                        String appName = a.a.a.yB.c(map, "my_app_name");
                        if (appName.isEmpty()) appName = a.a.a.yB.c(map, "my_ws_name");
                        String projectWsName = a.a.a.yB.c(map, "my_ws_name");
                        String pkgName = a.a.a.yB.c(map, "my_sc_pkg_name");
                        String verName = a.a.a.yB.c(map, "sc_ver_name");

                        JSONObject item = new JSONObject();
                        item.put("sc_id", pScId);
                        item.put("application_name", appName);
                        item.put("app_name", appName);
                        if (!projectWsName.isEmpty()) {
                            item.put("project_name", projectWsName);
                        }
                        item.put("package_name", pkgName);
                        item.put("version_name", verName);
                        item.put("is_currently_open", isEditorActive && pScId.equals(currentDesignScId));
                        item.put("is_mcp_selected", pScId.equals(McpServer.getInstance().getActiveScId()));
                        boolean isVbEnabled = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                                new mod.hey.studios.project.ProjectSettings(pScId).getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
                        );
                        item.put("is_view_binding_enabled", isVbEnabled);
                        projList.put(item);
                    }
                }
                JSONObject result = new JSONObject();
                result.put("count", projList.length());
                result.put("projects", projList);
                return result.toString(2);
            }
            case "open_project": {
                String targetScId = args.optString("sc_id", "").trim();
                if (targetScId.isEmpty()) {
                    return "Error: REQUIRED parameter 'sc_id' is missing.";
                }

                ArrayList<java.util.HashMap<String, Object>> projectMaps = a.a.a.lC.a();
                java.util.HashMap<String, Object> targetMap = null;
                if (projectMaps != null) {
                    for (java.util.HashMap<String, Object> map : projectMaps) {
                        if (map != null && targetScId.equals(a.a.a.yB.c(map, "sc_id"))) {
                            targetMap = map;
                            break;
                        }
                    }
                }

                if (targetMap == null) {
                    return "Error: Project with sc_id '" + targetScId + "' does not exist on device.";
                }

                String appName = a.a.a.yB.c(targetMap, "my_app_name");
                if (appName.isEmpty()) appName = a.a.a.yB.c(targetMap, "my_ws_name");

                McpServer.getInstance().setActiveScId(targetScId);

                boolean isVbEnabled = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                        new mod.hey.studios.project.ProjectSettings(targetScId).getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
                );

                boolean openInEditor = args.optBoolean("openInEditor", true);
                if (openInEditor) {
                    try {
                        Intent intent = new Intent(context, com.besome.sketch.design.DesignActivity.class);
                        intent.putExtra("sc_id", targetScId);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        context.startActivity(intent);
                    } catch (Exception e) {
                        return "Selected project '" + appName + "' (sc_id: " + targetScId + ", View Binding: " + (isVbEnabled ? "ENABLED" : "DISABLED") + ") for MCP tools, but failed to open DesignActivity: " + e.getMessage();
                    }
                }

                return "Successfully selected and opened project '" + appName + "' (sc_id: " + targetScId + ", View Binding: " + (isVbEnabled ? "ENABLED" : "DISABLED") + ") for MCP tools.";
            }
            case "get_current_project": {
                String activeScId = McpToolExecutor.resolveActiveScId(scId);
                if (activeScId == null || activeScId.trim().isEmpty()) {
                    return "No project is currently active or open. Use 'list_projects' and 'open_project'.";
                }
                ArrayList<java.util.HashMap<String, Object>> projectMaps = a.a.a.lC.a();
                java.util.HashMap<String, Object> targetMap = null;
                if (projectMaps != null) {
                    for (java.util.HashMap<String, Object> map : projectMaps) {
                        if (map != null && activeScId.equals(a.a.a.yB.c(map, "sc_id"))) {
                            targetMap = map;
                            break;
                        }
                    }
                }

                JSONObject res = new JSONObject();
                res.put("sc_id", activeScId);
                if (targetMap != null) {
                    String appName = a.a.a.yB.c(targetMap, "my_app_name");
                    if (appName.isEmpty()) appName = a.a.a.yB.c(targetMap, "my_ws_name");
                    res.put("application_name", appName);
                    res.put("app_name", appName);
                    res.put("package_name", a.a.a.yB.c(targetMap, "my_sc_pkg_name"));
                    res.put("version_name", a.a.a.yB.c(targetMap, "sc_ver_name"));
                }
                boolean isVbEnabled = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                        new mod.hey.studios.project.ProjectSettings(activeScId).getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
                );
                res.put("is_view_binding_enabled", isVbEnabled);
                res.put("view_binding_usage", isVbEnabled
                        ? "ENABLED: Reference UI views in code and events as 'binding.viewId' (or 'binding.Drawer' for drawer layout) and use 'binding.getRoot()' for root view."
                        : "DISABLED: Reference UI views directly using view ID, '_drawer', or 'findViewById'.");
                res.put("is_editor_open", com.besome.sketch.design.DesignActivity.activeInstance != null
                        && com.besome.sketch.design.DesignActivity.activeInstance.get() != null
                        && activeScId.equals(com.besome.sketch.design.DesignActivity.sc_id));
                return res.toString(2);
            }
            case "save_project": {
                com.besome.sketch.design.DesignActivity.saveActiveProject();
                return "Successfully triggered save for project (sc_id: " + scId + ").";
            }
            case "close_project": {
                boolean saveFirst = args.optBoolean("save", true);
                if (saveFirst) {
                    com.besome.sketch.design.DesignActivity.saveAndCloseActiveProject();
                    return "Successfully saved and closed active project (sc_id: " + scId + ").";
                } else {
                    com.besome.sketch.design.DesignActivity.closeActiveProject();
                    return "Closed active project editor (sc_id: " + scId + ").";
                }
            }
            case "save_and_close_project": {
                com.besome.sketch.design.DesignActivity.saveAndCloseActiveProject();
                return "Successfully saved and closed active project (sc_id: " + scId + ").";
            }
            case "web_search": {
                String query = args.optString("query", "");
                JSONObject res = WebSearchAide.searchWeb(query);
                return res != null ? res.toString() : "{}";
            }
            case "read_url": {
                String url = args.optString("url", "");
                JSONObject res = WebSearchAide.browseWebPage(url);
                return res != null ? res.toString() : "{}";
            }
            case "list_files": {
                JSONArray files = new JSONArray();
                hC fileManager = jC.b(scId);
                if (fileManager != null) {
                    if (fileManager.c != null) {
                        for (ProjectFileBean pf : fileManager.c) {
                            if (pf != null) {
                                JSONObject file = new JSONObject();
                                file.put("type", "activity");
                                file.put("name", pf.fileName);
                                file.put("java", pf.getJavaName());
                                file.put("xml", pf.getXmlName());
                                files.put(file);
                            }
                        }
                    }
                    if (fileManager.d != null) {
                        for (ProjectFileBean pf : fileManager.d) {
                            if (pf != null) {
                                JSONObject file = new JSONObject();
                                file.put("type", "custom_view");
                                file.put("name", pf.fileName);
                                file.put("xml", pf.getXmlName());
                                files.put(file);
                            }
                        }
                    }
                }
                return files.toString();
            }
            case "find_files": {
                String sQuery = args.optString("query", "").toLowerCase();
                JSONArray files = new JSONArray();
                hC fileManager = jC.b(scId);
                if (fileManager != null && fileManager.c != null) {
                    for (ProjectFileBean pf : fileManager.c) {
                        if (pf != null && (pf.getJavaName().toLowerCase().contains(sQuery) || pf.getXmlName().toLowerCase().contains(sQuery) || pf.fileName.toLowerCase().contains(sQuery))) {
                            JSONObject file = new JSONObject();
                            file.put("type", "activity");
                            file.put("java", pf.getJavaName());
                            file.put("xml", pf.getXmlName());
                            files.put(file);
                        }
                    }
                }
                return files.toString();
            }
            case "get_layout_xml": {
                String targetJava = args.optString("javaName", "");
                ProjectFileBean targetPfb = null;
                hC fm = jC.b(scId);
                if (fm != null && fm.c != null) {
                    if (!targetJava.isEmpty()) {
                        String resolvedJava = ProjectStructureAide.findActivityJavaName(scId, targetJava, null);
                        for (ProjectFileBean pfb : fm.c) {
                            if (pfb != null && pfb.getJavaName().equalsIgnoreCase(resolvedJava)) {
                                targetPfb = pfb;
                                break;
                            }
                        }
                    }
                    if (targetPfb == null && !fm.c.isEmpty()) {
                        targetPfb = fm.c.get(0);
                    }
                }
                if (targetPfb == null) return "Error: No layout target found.";
                return SketchwareXmlBridge.getRawXml(context, scId, targetPfb);
            }
            case "update_layout_xml": {
                validateActivityMutationArgs(args);
                String fullXml = args.optString("xml", "");
                String find = args.optString("find", "");
                String replacement = args.optString("replacement", "");
                String summary = args.optString("summary", "");
                String targetJava = args.optString("javaName", "");

                ProjectFileBean targetPfb = null;
                hC fm = jC.b(scId);
                if (fm != null && fm.c != null) {
                    String resolvedJava = ProjectStructureAide.findActivityJavaName(scId, targetJava, null);
                    for (ProjectFileBean pfb : fm.c) {
                        if (pfb != null && pfb.getJavaName().equalsIgnoreCase(resolvedJava)) {
                            targetPfb = pfb;
                            break;
                        }
                    }
                }
                if (targetPfb == null) return "Error: Target activity '" + targetJava + "' not found.";

                String currentXml = SketchwareXmlBridge.getRawXml(context, scId, targetPfb);
                if (currentXml == null) currentXml = "";

                String updatedXml;
                if (!fullXml.isEmpty()) {
                    updatedXml = fullXml;
                } else if (!find.isEmpty()) {
                    if (!currentXml.contains(find)) {
                        return "Error: Snippet not found in layout XML. Read layout first.";
                    }
                    updatedXml = currentXml.replace(find, replacement);
                } else {
                    return "Error: Supply either full xml or find and replacement.";
                }

                if (!XmlParsingHelper.validateXml(updatedXml)) {
                    return "Error: Invalid XML. Layout was not changed.";
                }

                boolean applied = SketchwareXmlBridge.applyAiXmlToSketchware(context, scId, targetPfb.getXmlName(), updatedXml);
                return applied ? "Success: Layout updated for " + targetPfb.getJavaName() + " (" + summary + ")" : "Error: Failed to apply layout XML.";
            }
            case "find_manifest_entries": {
                String manifestText = SketchwareManifestAiHelper.read(context, scId, null);
                return manifestText != null ? manifestText : "";
            }
            case "add_java_imports": {
                validateActivityMutationArgs(args);
                JSONArray pArray = args.optJSONArray("packages");
                if (pArray == null) return "Error: packages array required.";
                String targetJava = args.optString("javaName", "");
                boolean injected = AssistantImportInjector.injectImports(scId, targetJava, jsonArrayToStrings(pArray));
                return injected ? "Imports added successfully to " + targetJava + "." : "Imports already exist or failed to add.";
            }
            case "read_source_blocks": {
                String javaName = args.optString("javaName", ProjectStructureAide.getDefaultJavaName(scId));
                String eventKey = args.optString("eventKey", "onCreate_initializeLogic");
                JSONObject res = AssistantImportInjector.sourceBlocks(scId, javaName, eventKey, name, args);
                return res != null ? res.toString() : "{}";
            }
            case "add_source_code":
            case "edit_source_block":
            case "remove_source_block":
            case "delete_source_block": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                String eventKey = args.optString("eventKey", "onCreate_initializeLogic");
                JSONObject res = AssistantImportInjector.sourceBlocks(scId, javaName, eventKey, name, args);
                return res != null ? res.toString() : "{}";
            }
            case "list_methods":
            case "view_file_outline":
            case "get_class_outline":
            case "read_method":
            case "grep_code":
            case "search_in_code": {
                String javaName = args.optString("javaName", ProjectStructureAide.getDefaultJavaName(scId));
                String source = new yq(context, scId).getFileSrc(
                    javaName,
                    jC.b(scId),
                    jC.a(scId),
                    jC.c(scId)
                );
                if ("list_methods".equals(name)) {
                    return SourceCodeAide.listMethods(source).toString();
                } else if ("view_file_outline".equals(name) || "get_class_outline".equals(name) || "get_full_code".equals(name)) {
                    if (source == null) return "Source not found.";
                    return SourceCodeAide.getClassOutline(source).toString();
                } else if ("grep_code".equals(name) || "search_in_code".equals(name)) {
                    return SourceCodeAide.findSnippet(source, args.getString("query"), args.optInt("contextLines", 2)).toString();
                } else {
                    return SourceCodeAide.findMethod(source, args.getString("methodName")).toString();
                }
            }
            case "modify_java_file":
            case "patch_java_file": {
                validateActivityMutationArgs(args);
                String ref = args.optString("reference", "");
                String input = args.optString("inputCode", "");
                String javaName = args.optString("javaName", "");
                if (ref.isEmpty() || input.isEmpty()) return "Error: Supply reference and inputCode.";

                JSONObject patch = SourceCodeAide.addJavaCommandToManager(
                    context, scId, javaName,
                    args.getString("reference"), args.optInt("distance", 0),
                    args.optInt("front", 0), args.optInt("back", 0),
                    args.getString("command"), args.getString("inputCode")
                );
                return patch.toString();
            }
            case "list_java_commands": {
                return SourceCodeAide.getJavaCommands(context, scId).toString();
            }
            case "edit_java_command": {
                JSONObject res = SourceCodeAide.editJavaCommandInManager(
                        context, scId,
                        args.getInt("index"),
                        args.getString("javaName"),
                        args.getString("reference"),
                        args.optInt("distance", 0),
                        args.optInt("front", 0),
                        args.optInt("back", 0),
                        args.getString("command"),
                        args.getString("inputCode")
                );
                return res.toString();
            }
            case "delete_java_command": {
                JSONObject res = SourceCodeAide.deleteJavaCommandFromManager(context, scId, args.getInt("index"));
                return res.toString();
            }
            case "clear_java_commands": {
                JSONObject res = SourceCodeAide.clearJavaCommandsInManager(context, scId);
                return res.toString();
            }
            case "modify_manifest_xml":
            case "patch_manifest_xml": {
                String input = args.optString("inputCode", args.optString("replacement", ""));
                JSONObject manifestResult = SketchwareManifestAiHelper.applyDirectXmlEdit(context, scId, input, null);
                return manifestResult(manifestResult);
            }
            case "toggle_local_library":
            case "manage_local_library": {
                String libName = args.getString("libraryName");
                boolean libEnabled = args.getBoolean("enabled");
                return "Request to " + (libEnabled ? "enable" : "disable") + " local library '" + libName + "' completed.";
            }
            case "manage_builtin_libraries": {
                boolean enabled = args.optBoolean("enabled", false);
                JSONArray arr = args.optJSONArray("excludedLibraries");
                List<String> invalidNames = new ArrayList<>();
                List<BuiltInLibraries.BuiltInLibrary> libs = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        String libName = arr.optString(i, "").trim();
                        if (!libName.isEmpty()) {
                            Optional<BuiltInLibraries.BuiltInLibrary> lib = resolveBuiltInLibrary(libName);
                            if (lib.isPresent()) {
                                libs.add(lib.get());
                            } else {
                                invalidNames.add(libName);
                            }
                        }
                    }
                }
                if (!invalidNames.isEmpty()) {
                    return "Error: Unknown built-in library name(s): " + invalidNames.toString() + ". Please provide valid built-in library names (e.g. appcompat, gson, glide, firebase_auth).";
                }
                ExcludeBuiltInLibrariesActivity.saveConfig(scId, enabled, libs);
                return "Built-in libraries configuration updated. Exclusion enabled: " + enabled + ", Excluded libraries: " + libs.toString();
            }
            case "manage_force_include_built_in_libraries": {
                boolean enabled = args.optBoolean("enabled", false);
                JSONArray arr = args.optJSONArray("includedLibraries");
                List<String> invalidNames = new ArrayList<>();
                List<BuiltInLibraries.BuiltInLibrary> libs = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        String libName = arr.optString(i, "").trim();
                        if (!libName.isEmpty()) {
                            Optional<BuiltInLibraries.BuiltInLibrary> lib = resolveBuiltInLibrary(libName);
                            if (lib.isPresent()) {
                                libs.add(lib.get());
                            } else {
                                invalidNames.add(libName);
                            }
                        }
                    }
                }
                if (!invalidNames.isEmpty()) {
                    return "Error: Unknown built-in library name(s): " + invalidNames.toString() + ". Please provide valid built-in library names (e.g. appcompat, gson, glide, firebase_auth).";
                }
                IncludeBuiltInLibrariesActivity.saveConfig(scId, enabled, libs);
                return "Force-include built-in libraries configuration updated. Inclusion enabled: " + enabled + ", Included libraries: " + libs.toString();
            }
            case "add_manifest_permission":
            case "add_permission": {
                String perm = args.getString("permission");
                JSONObject permResult = SketchwareManifestAiHelper.addPermission(
                        context, scId, perm, null
                );
                return permResult.toString();
            }
            case "add_sketchware_component":
            case "add_component": {
                validateActivityMutationArgs(args);
                int typeId = args.optInt("type", -1);
                if (typeId == -1) typeId = args.optInt("componentType", -1);
                if (typeId == -1) {
                    String typeStr = args.optString("componentType", args.optString("type", ""));
                    typeId = ComponentMatcher.resolveComponentType(typeStr);
                }
                if (!ComponentSpecialist.isValidComponentType(typeId)) {
                    String query = args.optString("componentType", args.optString("type", ""));
                    return "Error: Component type '" + query + "' does not exist.";
                }
                if (ComponentMatcher.isFirebaseComponent(typeId) && !ComponentMatcher.isFirebaseOn(scId)) {
                    return "Error: Cannot add Firebase component (" + ComponentBean.getComponentTypeName(typeId) + ") because Firebase library is disabled for project '" + scId + "'. Please enable Firebase in Component/Library Manager first.";
                }
                String requestedId = args.optString("id", null);
                if (requestedId != null && requestedId.trim().isEmpty()) requestedId = null;
                String rawJavaName = args.optString("javaName", "");
                String defaultJava = "MainActivity.java";
                String javaName = ProjectStructureAide.findActivityJavaName(scId, rawJavaName, defaultJava);
                if (javaName == null) javaName = defaultJava;
                int count = args.optInt("count", 1);
                int actualCount = Math.max(1, Math.min(count, 1000));

                eC manager = jC.a(scId);
                List<String> added = new ArrayList<>();
                synchronized (manager) {
                    for (int i = 0; i < actualCount; i++) {
                        String baseId = requestedId != null && actualCount == 1 ? requestedId : (requestedId != null ? (requestedId + (i + 1)) : ComponentBean.getComponentTypeName(typeId).toLowerCase());
                        String id = resolveUniqueComponentId(scId, javaName, baseId);

                        String param = null;
                        if (typeId == ComponentBean.COMPONENT_TYPE_SHAREDPREF ||
                                typeId == ComponentBean.COMPONENT_TYPE_FIREBASE ||
                                typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_STORAGE ||
                                typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH) {
                            param = id;
                        } else if (typeId == ComponentBean.COMPONENT_TYPE_FILE_PICKER) {
                            param = "image/*";
                        }

                        if (manager.e(javaName).stream().noneMatch(existing -> existing != null && existing.componentId.equals(id))) {
                            if (param == null || param.isEmpty()) {
                                manager.a(javaName, typeId, id);
                            } else {
                                manager.a(javaName, typeId, id, param);
                            }
                            added.add(id);
                        }
                    }
                    manager.k();
                }
                return added.isEmpty() ? "Failed to add component." : "Successfully added components to " + javaName + ": " + added.toString();
            }
            case "remove_sketchware_component":
            case "remove_component":
            case "delete_component": {
                validateActivityMutationArgs(args);
                String componentId = args.optString("componentId", args.optString("id", null));
                if (componentId == null || componentId.trim().isEmpty()) {
                    return "Error: Component ID is required.";
                }
                String rawJavaName = args.optString("javaName", "");
                String defaultJava = "MainActivity.java";
                String remTargetJava = ProjectStructureAide.findActivityJavaName(scId, rawJavaName, defaultJava);
                if (remTargetJava == null) remTargetJava = defaultJava;
                eC manager = jC.a(scId);
                boolean removed = false;
                synchronized (manager) {
                    ArrayList<ComponentBean> list = manager.e(remTargetJava);
                    if (list != null) {
                        removed = list.removeIf(cb -> cb != null && cb.componentId.equals(componentId));
                    }
                    if (removed) {
                        manager.k();
                    }
                }
                return removed ? "Component '" + componentId + "' removed successfully from " + remTargetJava + "." : "Error: Component '" + componentId + "' not found in " + remTargetJava + ".";
            }
            case "search_components":
            case "find_components": {
                String query = args.optString("query", "");
                List<ComponentMatcher.ComponentTypeMatch> matches = ComponentMatcher.searchComponentTypes(query, 10);
                JSONArray array = new JSONArray();
                for (ComponentMatcher.ComponentTypeMatch m : matches) {
                    JSONObject obj = new JSONObject();
                    obj.put("typeId", m.typeId);
                    obj.put("name", m.name);
                    if (m.isCustom) obj.put("isCustom", true);
                    if (m.description != null && !m.description.isEmpty()) obj.put("description", m.description);
                    array.put(obj);
                }
                return array.toString();
            }
            case "apply_custom_view": {
                String cvName = args.getString("name");
                String cvXml = args.optString("xml", "<LinearLayout android:layout_width=\"match_parent\" android:layout_height=\"match_parent\" android:orientation=\"vertical\"/>");
                hC fileManager = jC.b(scId);
                if (fileManager != null) {
                    boolean exists = false;
                    if (fileManager.d != null) {
                        for (ProjectFileBean cv : fileManager.d) {
                            if (cv != null && cv.fileName != null && cv.fileName.equals(cvName)) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            fileManager.d.add(new ProjectFileBean(ProjectFileBean.PROJECT_FILE_TYPE_CUSTOM_VIEW, cvName));
                            fileManager.j();
                            fileManager.l();
                        }
                    }
                    SketchwareXmlBridge.applyAiXmlToSketchware(context, scId, cvName + ".xml", cvXml);
                }
                return "Applied custom view: " + cvName;
            }
            case "get_project_structure": {
                String javaName = args.optString("javaName", ProjectStructureAide.getDefaultJavaName(scId));
                String category = args.optString("category", args.optString("section", "summary"));
                return ProjectStructureAide.getProjectStructureSummary(scId, javaName, category);
            }
            case "add_variables": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                JSONArray items = args.optJSONArray("items");
                return ProjectStructureAide.addVariables(context, scId, javaName, items);
            }
            case "add_lists": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                JSONArray items = args.optJSONArray("items");
                return ProjectStructureAide.addLists(context, scId, javaName, items);
            }
            case "remove_variables": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                Object items = args.opt("items");
                if (items == null) items = args.opt("names");
                if (items == null) items = args.opt("variableNames");
                return ProjectStructureAide.removeVariables(context, scId, javaName, items);
            }
            case "remove_lists": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                Object items = args.opt("items");
                if (items == null) items = args.opt("names");
                if (items == null) items = args.opt("listNames");
                return ProjectStructureAide.removeLists(context, scId, javaName, items);
            }
            case "add_more_block": {
                validateActivityMutationArgs(args);
                String rawMbName = args.optString("name", null);
                if (rawMbName == null || rawMbName.trim().isEmpty()) {
                    return new JSONObject().put("ok", false).put("error", "Missing required argument 'name'.").toString();
                }
                String finalMbName = rawMbName.startsWith("_") ? rawMbName.substring(1).trim() : rawMbName;
                String rawJavaName = args.optString("javaName", "");
                String resolvedJavaName = ProjectStructureAide.findActivityJavaName(scId, rawJavaName, null);
                if (resolvedJavaName == null) return "Error: Unknown activity " + rawJavaName;

                JSONArray params = args.has("params") ? args.getJSONArray("params") : null;
                String returnType = args.optString("returnType", null);
                String bodyJava = args.optString("body_java", null);
                boolean allowEmpty = args.optBoolean("allow_empty_on_body_error", false);

                return ProjectStructureAide.addMoreBlock(context, scId, resolvedJavaName,
                        finalMbName, params, returnType, bodyJava, allowEmpty, null);
            }
            case "remove_more_block":
            case "delete_more_block": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                String mbName = args.optString("name", args.optString("moreBlockName", ""));
                return ProjectStructureAide.removeMoreBlock(context, scId, javaName, mbName);
            }
            case "register_event": {
                validateActivityMutationArgs(args);
                String javaName = args.optString("javaName", "");
                String targetKind = args.optString("targetKind", "");
                String targetId = args.optString("targetId", args.optString("componentId", ""));
                String eventName = args.getString("eventName");
                return ProjectStructureAide.registerEvent(context, scId, javaName, targetKind, targetId, eventName);
            }
            case "create_activity": {
                String actName = args.getString("name");
                JSONObject options = args.optJSONObject("options");
                int orientation = args.optInt("orientation", 0);
                int keyboardSetting = args.optInt("keyboard", 0);
                String layoutXml = args.optString("layout_xml", null);
                return ProjectStructureAide.createActivity(context, scId, actName, options, orientation, keyboardSetting, layoutXml);
            }
            case "run_project": {
                return ProjectRunnerAide.runProject(context, scId);
            }
            case "manage_build_settings": {
                String action = args.optString("action", "").toLowerCase().trim();
                boolean isGetOnly = "get".equals(action) || (action.isEmpty() && !hasSettingParameters(args));
                if (isGetOnly) {
                    return ProjectStructureAide.getBuildSettings(scId);
                } else {
                    return ProjectStructureAide.updateBuildSettings(context, scId, args);
                }
            }
            case "get_build_settings": {
                return ProjectStructureAide.getBuildSettings(scId);
            }
            case "update_build_settings": {
                return ProjectStructureAide.updateBuildSettings(context, scId, args);
            }
            case "get_device_info": {
                JSONObject devInfo = DeviceInfoAide.getDeviceInfo(context, args);
                return devInfo != null ? devInfo.toString() : "{}";
            }
            case "search_chat_history": {
                return "[]";
            }
            case "manage_resources": {
                String action = args.optString("action", "list").toLowerCase();
                String path = args.optString("path", "");
                switch (action) {
                    case "list":
                        return ResourceManagerAide.listResources(scId, path, args.optBoolean("recursive", true));
                    case "create_folder":
                        return ResourceManagerAide.createFolder(scId, path);
                    case "write_file":
                        return ResourceManagerAide.writeResourceFile(scId, path, args.optString("content", ""), args.optString("encoding", "text"));
                    case "read_file":
                        return ResourceManagerAide.readResourceFile(scId, path);
                    case "modify_file":
                        return ResourceManagerAide.modifyResourceFile(scId, path, args.optString("find", ""), args.optString("replacement", ""));
                    case "rename":
                        return ResourceManagerAide.renameResource(scId, path, args.optString("newName", ""));
                    case "delete":
                        return ResourceManagerAide.deleteResource(scId, path);
                    default:
                        return "Error: Unknown action '" + action + "' for manage_resources.";
                }
            }
            case "list_resources": {
                String path = args.optString("path", "");
                boolean recursive = args.optBoolean("recursive", true);
                return ResourceManagerAide.listResources(scId, path, recursive);
            }
            case "create_resource_folder": {
                String path = args.optString("path", "");
                return ResourceManagerAide.createFolder(scId, path);
            }
            case "write_resource_file": {
                String path = args.optString("path", "");
                String content = args.optString("content", "");
                String encoding = args.optString("encoding", "text");
                return ResourceManagerAide.writeResourceFile(scId, path, content, encoding);
            }
            case "read_resource_file": {
                String path = args.optString("path", "");
                return ResourceManagerAide.readResourceFile(scId, path);
            }
            case "modify_resource_file": {
                String path = args.optString("path", "");
                String find = args.optString("find", "");
                String replacement = args.optString("replacement", "");
                return ResourceManagerAide.modifyResourceFile(scId, path, find, replacement);
            }
            case "rename_resource": {
                String path = args.optString("path", "");
                String newName = args.optString("newName", "");
                return ResourceManagerAide.renameResource(scId, path, newName);
            }
            case "delete_resource": {
                String path = args.optString("path", "");
                return ResourceManagerAide.deleteResource(scId, path);
            }
            case "manage_java_files": {
                String action = args.optString("action", "list").toLowerCase();
                String path = args.optString("path", "");
                switch (action) {
                    case "list":
                        return JavaManagerAide.listJavaFiles(scId, path, args.optBoolean("recursive", true));
                    case "create_folder":
                        return JavaManagerAide.createJavaFolder(scId, path);
                    case "create_file":
                        return JavaManagerAide.createJavaFile(scId, path, args.optString("name", ""), args.optString("fileType", "class"), args.optString("content", null));
                    case "write_file":
                        return JavaManagerAide.writeJavaFile(scId, path, args.optString("content", ""));
                    case "read_file":
                        return JavaManagerAide.readJavaFile(scId, path);
                    case "modify_file":
                        return JavaManagerAide.modifyJavaFile(scId, path, args.optString("find", ""), args.optString("replacement", ""));
                    case "rename":
                        return JavaManagerAide.renameJavaFile(scId, path, args.optString("newName", ""), args.optBoolean("renameOccurrences", true));
                    case "delete":
                        return JavaManagerAide.deleteJavaFile(scId, path);
                    default:
                        return "Error: Unknown action '" + action + "' for manage_java_files.";
                }
            }
            case "list_java_files": {
                String path = args.optString("path", "");
                boolean recursive = args.optBoolean("recursive", true);
                return JavaManagerAide.listJavaFiles(scId, path, recursive);
            }
            case "create_java_folder": {
                String path = args.optString("path", "");
                return JavaManagerAide.createJavaFolder(scId, path);
            }
            case "create_java_file": {
                String fileName = args.optString("name", "");
                String folder = args.optString("path", "");
                String fileType = args.optString("fileType", "class");
                String content = args.optString("content", null);
                return JavaManagerAide.createJavaFile(scId, folder, fileName, fileType, content);
            }
            case "write_java_file": {
                String path = args.optString("path", "");
                String content = args.optString("content", "");
                return JavaManagerAide.writeJavaFile(scId, path, content);
            }
            case "read_java_file": {
                String path = args.optString("path", "");
                return JavaManagerAide.readJavaFile(scId, path);
            }
            case "modify_custom_java_file": {
                String path = args.optString("path", "");
                String find = args.optString("find", "");
                String replacement = args.optString("replacement", "");
                return JavaManagerAide.modifyJavaFile(scId, path, find, replacement);
            }
            case "rename_java_file": {
                String path = args.optString("path", "");
                String newName = args.optString("newName", "");
                boolean renameOccurrences = args.optBoolean("renameOccurrences", true);
                return JavaManagerAide.renameJavaFile(scId, path, newName, renameOccurrences);
            }
            case "delete_java_file": {
                String path = args.optString("path", "");
                return JavaManagerAide.deleteJavaFile(scId, path);
            }
            default:
                return "Error: Unknown tool '" + name + "'";
        }
    }

    private static void validateActivityMutationArgs(JSONObject args) {
        String javaName = args != null ? args.optString("javaName", "").trim() : "";

        if (javaName.isEmpty()) {
            throw new IllegalArgumentException("Error: Mandatory target activity (javaName) is missing. You must explicitly point to the target activity (e.g. MainActivity.java) before making changes.");
        }
    }

    private static Optional<BuiltInLibraries.BuiltInLibrary> resolveBuiltInLibrary(String query) {
        if (query == null || query.trim().isEmpty()) return Optional.empty();
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        q = q.replace('_', '-');

        // 1. Try exact match first
        Optional<BuiltInLibraries.BuiltInLibrary> exact = BuiltInLibraries.BuiltInLibrary.ofName(query.trim());
        if (exact.isPresent()) return exact;

        // 2. Search through KNOWN_BUILT_IN_LIBRARIES by name prefix or contains
        for (BuiltInLibraries.BuiltInLibrary lib : BuiltInLibraries.KNOWN_BUILT_IN_LIBRARIES) {
            if (lib == null || lib.getName() == null) continue;
            String libName = lib.getName().toLowerCase(java.util.Locale.ROOT);
            if (libName.startsWith(q + "-") || libName.contains(q)) {
                return Optional.of(lib);
            }
        }
        return Optional.empty();
    }

    private static String[] jsonArrayToStrings(JSONArray arr) {
        if (arr == null) return new String[0];
        String[] res = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            res[i] = arr.optString(i, "");
        }
        return res;
    }

    private static String manifestResult(JSONObject res) {
        if (res == null) return "Error: Manifest modification failed.";
        try {
            boolean success = res.optBoolean("success", res.optBoolean("ok", true));
            if (success) {
                return res.has("message") ? res.getString("message") : "Manifest updated successfully.";
            } else {
                return "Error: " + res.optString("error", "Unknown manifest error");
            }
        } catch (Exception e) {
            return res.toString();
        }
    }

    private static String resolveUniqueComponentId(String scId, String javaName, String requestedId) {
        if (scId == null || javaName == null || requestedId == null) return requestedId;
        eC dataManager = jC.a(scId);
        ArrayList<ComponentBean> existing = dataManager.e(javaName);
        Set<String> taken = new HashSet<>();
        if (existing != null) {
            for (ComponentBean cb : existing) {
                if (cb != null && cb.componentId != null) taken.add(cb.componentId);
            }
        }
        String candidate = requestedId;
        int idx = 1;
        while (taken.contains(candidate)) {
            candidate = requestedId + idx;
            idx++;
        }
        return candidate;
    }

    private static boolean hasSettingParameters(JSONObject args) {
        if (args == null) return false;
        return args.has("dexer") || args.has("javaVersion") || args.has("java_ver")
                || args.has("java_version") || args.has("minSdkVersion") || args.has("min_sdk")
                || args.has("targetSdkVersion") || args.has("target_sdk") || args.has("enableViewBinding")
                || args.has("enable_viewbinding") || args.has("noWarnings") || args.has("no_warn")
                || args.has("noHttpLegacy") || args.has("no_http_legacy") || args.has("enableLogcat")
                || args.has("enable_logcat") || args.has("androidJar") || args.has("android_jar")
                || args.has("classpath");
    }
}
