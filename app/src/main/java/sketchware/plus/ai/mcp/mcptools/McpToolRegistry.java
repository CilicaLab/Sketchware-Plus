package sketchware.plus.ai.mcp.mcptools;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated tool schema registry for MCP AI agents.
 * Enforces mandatory activity targeting (javaName) for all mutating operations.
 */
public final class McpToolRegistry {

    private McpToolRegistry() {
    }

    public static JSONArray getAllTools() {
        JSONArray t = new JSONArray();

        t.put(createTool("web_search", "Search web (DuckDuckGo)",
                new ParameterBuilder().addProperty("query", "string", "query").setRequired("query").build()));

        t.put(createTool("read_url", "Fetch URL content",
                new ParameterBuilder().addProperty("url", "string", "full URL").setRequired("url").build()));

        t.put(createTool("list_projects", "List all saved Sketchware projects on device with sc_id, app_name, package_name, version, and active status.",
                new ParameterBuilder().build()));

        t.put(createTool("open_project", "Select or open a project by sc_id for MCP tools to target. Optionally opens the project in the editor on screen.",
                new ParameterBuilder()
                        .addProperty("sc_id", "string", "REQUIRED project ID, e.g. '601'")
                        .addProperty("openInEditor", "boolean", "Optional: true to open DesignActivity on device screen (default true)")
                        .setRequired("sc_id").build()));

        t.put(createTool("get_current_project", "Get details of the currently selected/active project for MCP tools.",
                new ParameterBuilder().build()));

        t.put(createTool("save_project", "Save all unsaved changes for the currently open or active project.",
                new ParameterBuilder().build()));

        t.put(createTool("close_project", "Close the active project editor screen (DesignActivity). Optionally save before closing.",
                new ParameterBuilder()
                        .addProperty("save", "boolean", "Optional: whether to save project before closing (default true)")
                        .build()));

        t.put(createTool("save_and_close_project", "Save all unsaved project changes and close the active project editor.",
                new ParameterBuilder().build()));

        t.put(createTool("list_files", "List project Java/Kotlin/XML files",
                new ParameterBuilder().build()));

        t.put(createTool("find_files", "Find files by name",
                new ParameterBuilder().addProperty("query", "string", "name or part").setRequired("query").build()));

        t.put(createTool("list_java_commands", "List all registered Java commands in the Java Command Manager for the active project.",
                new ParameterBuilder().build()));

        t.put(createTool("edit_java_command", "Edit an existing Java command in the Java Command Manager by 0-based index.",
                new ParameterBuilder()
                        .addProperty("index", "integer", "REQUIRED 0-based index of command to edit")
                        .addProperty("javaName", "string", "Target Java file, e.g. 'MainActivity.java'")
                        .addProperty("reference", "string", "EXACT anchor line in source code")
                        .addProperty("command", "string", "insert|add|replace|find-replace")
                        .addProperty("inputCode", "string", "Code to insert or replace")
                        .addProperty("distance", "integer", "Optional offset distance from anchor line (default 0)")
                        .addProperty("front", "integer", "Optional lines to delete before anchor line (default 0)")
                        .addProperty("back", "integer", "Optional lines to delete after anchor line (default 0)")
                        .setRequired("index", "javaName", "reference", "command", "inputCode").build()));

        t.put(createTool("delete_java_command", "Delete a Java command from the Java Command Manager by 0-based index.",
                new ParameterBuilder()
                        .addProperty("index", "integer", "REQUIRED 0-based index of command to delete")
                        .setRequired("index").build()));

        t.put(createTool("clear_java_commands", "Clear all commands from the Java Command Manager for the active project.",
                new ParameterBuilder().build()));

        t.put(createTool("get_layout_xml", "Read layout XML (full or section by viewId, query, or line range)",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional target activity")
                        .addProperty("viewId", "string", "optional specific view ID to inspect, e.g. 'btn_save' or 'tv_title'")
                        .addProperty("id", "string", "alias for viewId")
                        .addProperty("query", "string", "optional tag/keyword search, e.g. 'TextView' or 'textColor'")
                        .addProperty("line", "integer", "optional 1-based start line number to inspect")
                        .addProperty("end_line", "integer", "optional 1-based end line number")
                        .build()));

        t.put(createTool("update_layout_xml", "Create/modify activity layout views (never manifest). Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("xml", "string", "Full layout XML for a rewrite. Alternatively supply find and replacement.")
                        .addProperty("find", "string", "Exact unique snippet from the current layout")
                        .addProperty("replacement", "string", "New XML for that snippet, or empty to remove it")
                        .addProperty("summary", "string", "what changed")
                        .setRequired("javaName", "summary").build()));

        t.put(createTool("find_manifest_entries", "Search AndroidManifest.xml for permissions, activities, services, tags, or specific line numbers/ranges (e.g. '4', 'line 4', or '4-10')",
                new ParameterBuilder()
                        .addProperty("query", "string", "keyword/tag/permission or line number/range e.g. '4', 'line 4', '4-10'")
                        .addProperty("line", "integer", "optional specific line number to inspect (1-based)")
                        .addProperty("end_line", "integer", "optional end line number for line range")
                        .build()));

        t.put(createTool("add_java_imports", "Add imports to activity. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("packages", "array", "e.g. [\"java.util.List\"]", "string")
                        .setRequired("javaName", "packages").build()));

        t.put(createTool("read_source_blocks", "Read block IDs and their exact Java text in one event or More Block", sourceTargetRead().build()));
        t.put(createTool("add_source_code", "Append a new Add source directly block to the event's main chain. Must point at target activity (javaName).", sourceTargetWrite()
                .addProperty("code", "string", "Java statements. Invoke More Blocks as _name(...).")
                .setRequired("javaName", "code").build()));
        t.put(createTool("edit_source_block", "Edit one existing source block in place. Must point at target activity (javaName).", sourceTargetWrite()
                .addProperty("blockId", "string", "ID from read_source_blocks for the same event")
                .addProperty("find", "string", "Exact unique text, or the complete current block text")
                .addProperty("replacement", "string", "Replacement Java, or empty to remove the matched text")
                .setRequired("javaName", "blockId", "find", "replacement").build()));
        t.put(createTool("remove_source_block", "Remove one specific source block from an event or More Block by blockId or snippet match. Must point at target activity (javaName).", sourceTargetWrite()
                .addProperty("blockId", "string", "ID from read_source_blocks for the block to remove")
                .addProperty("find", "string", "Optional: unique text snippet or full code of the block to remove if blockId is not provided")
                .setRequired("javaName").build()));

        t.put(createTool("read_method", "Read method source",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "file")
                        .addProperty("methodName", "string", "method")
                        .setRequired("javaName", "methodName").build()));

        t.put(createTool("list_methods", "List method names in file",
                new ParameterBuilder().addProperty("javaName", "string", "file").setRequired("javaName").build()));

        t.put(createTool("view_file_outline", "Class outline (package, fields, method signatures + line numbers)",
                new ParameterBuilder().addProperty("javaName", "string", "file").setRequired("javaName").build()));

        t.put(createTool("grep_code", "Search keyword in file, returns lines with context",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "file")
                        .addProperty("query", "string", "keyword/snippet")
                        .addProperty("contextLines", "integer", "default 2")
                        .setRequired("javaName", "query").build()));

        t.put(createTool("modify_java_file", "Patch Java/Kotlin source file. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("reference", "string", "EXACT anchor line")
                        .addProperty("command", "string", "insert|add|replace|find-replace")
                        .addProperty("inputCode", "string", "new code")
                        .addProperty("distance", "integer", "offset from anchor, default 0")
                        .addProperty("front", "integer", "lines to delete before anchor")
                        .addProperty("back", "integer", "lines to delete after anchor")
                        .setRequired("javaName", "reference", "command", "inputCode").build()));

        t.put(createTool("modify_manifest_xml", "Change an exact snippet in AndroidManifest.xml. The complete result is validated before saving.",
                new ParameterBuilder()
                        .addProperty("find", "string", "Unique literal XML from the current manifest, including whitespace")
                        .addProperty("replacement", "string", "Replacement XML. Include the anchor to insert alongside it, or use empty text to delete it.")
                        .setRequired("find", "replacement").build()));

        t.put(createTool("toggle_local_library", "Enable/disable local library",
                new ParameterBuilder()
                        .addProperty("libraryName", "string", "folder name")
                        .addProperty("enabled", "boolean", "true=enable")
                        .setRequired("libraryName", "enabled").build()));

        t.put(createTool("manage_builtin_libraries", "Manage built-in libraries exclusion (enable/disable exclusion and set excluded library list such as appcompat, firebase_auth, glide, gson, etc.)",
                new ParameterBuilder()
                        .addProperty("enabled", "boolean", "true to enable library exclusion, false to include all built-in libraries")
                        .addProperty("excludedLibraries", "array", "optional list of library names to exclude, e.g. [\"appcompat\", \"gson\"]", "string")
                        .setRequired("enabled").build()));

        t.put(createTool("manage_force_include_built_in_libraries", "Manage force-include built-in libraries (enable/disable inclusion and set included library list such as appcompat, glide, gson, etc.)",
                new ParameterBuilder()
                        .addProperty("enabled", "boolean", "true to enable force inclusion, false to disable")
                        .addProperty("includedLibraries", "array", "optional list of library names to force include, e.g. [\"glide\", \"gson\"]", "string")
                        .setRequired("enabled").build()));

        t.put(createTool("add_manifest_permission", "Add manifest permission via SketchwareManifestAiHelper",
                new ParameterBuilder().addProperty("permission", "string", "e.g. android.permission.CAMERA")
                        .setRequired("permission").build()));

        t.put(createTool("add_sketchware_component", "Add non-UI Sketchware component. Must explicitly point at target activity (javaName). Note: Firebase components require Firebase library to be enabled in project settings first.",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("type", "integer", "type ID or non-UI component query (e.g. 2, 'sharedpref', 'timer')")
                        .addProperty("componentType", "string", "optional non-UI component query or name")
                        .addProperty("id", "string", "optional name/prefix")
                        .addProperty("count", "integer", "optional batch count")
                        .setRequired("javaName").build()));

        t.put(createTool("remove_sketchware_component", "Remove a non-UI Sketchware component from an activity. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("componentId", "string", "ID or query of non-UI component to remove")
                        .setRequired("javaName", "componentId").build()));

        t.put(createTool("search_components", "Search non-UI component types by query string (e.g. 'firebase', 'timer', 'picker')",
                new ParameterBuilder()
                        .addProperty("query", "string", "search query for non-UI components")
                        .build()));

        t.put(createTool("apply_custom_view", "Create/update custom view XML",
                new ParameterBuilder()
                        .addProperty("name", "string", "view name")
                        .addProperty("xml", "string", "XML")
                        .setRequired("name", "xml").build()));

        t.put(createTool("get_device_info", "Device metadata (time, hardware, display, battery, memory, storage)",
                new ParameterBuilder()
                        .addProperty("category", "string", "optional: all|time|hardware|display|battery|memory")
                        .build()));

        t.put(createTool("search_chat_history", "Search past messages to recall earlier instructions/context/code",
                new ParameterBuilder()
                        .addProperty("query", "string", "optional keyword")
                        .addProperty("role", "string", "optional: user|assistant|system|all (default all)")
                        .addProperty("limit", "integer", "optional, default 15, max 50")
                        .addProperty("startIndex", "integer", "optional start index")
                        .build()));

        t.put(createTool("get_project_structure", "Inspect project structure summary or specific category",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity, e.g. MainActivity.java")
                        .addPropertyEnum("category", "string", "optional category: summary, views, components, events, more_blocks, variables, lists, activities",
                                new String[]{"summary", "views", "components", "events", "more_blocks", "variables", "lists", "activities"})
                        .addProperty("section", "string", "alias for category")
                        .build()));

        t.put(createTool("add_variables", "Add variables to activity. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("items", "array", "e.g. [{\"name\":\"count\",\"type\":\"number\"}]")
                        .setRequired("javaName", "items").build()));

        t.put(createTool("add_lists", "Add lists to activity. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("items", "array", "e.g. [{\"name\":\"userList\",\"type\":\"string\"}]")
                        .setRequired("javaName", "items").build()));

        t.put(createTool("remove_variables", "Remove variables from activity by name. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("items", "array", "Variable names to remove, e.g. [\"count\", \"userName\"] or [{\"name\":\"count\"}]", "string")
                        .addProperty("names", "array", "Alias for items", "string")
                        .addProperty("variableNames", "array", "Alias for items", "string")
                        .setRequired("javaName").build()));

        t.put(createTool("remove_lists", "Remove lists from activity by name. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("items", "array", "List names to remove, e.g. [\"userList\", \"scores\"] or [{\"name\":\"userList\"}]", "string")
                        .addProperty("names", "array", "Alias for items", "string")
                        .addProperty("listNames", "array", "Alias for items", "string")
                        .setRequired("javaName").build()));

        t.put(createTool("add_more_block", "Create More Block (custom function). Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("name", "string", "More Block name without underscore prefix")
                        .addProperty("params", "array", "optional parameters")
                        .addPropertyEnum("returnType", "string", "optional", new String[]{"void", "string", "number", "boolean", "map", "list string", "list map", "view"})
                        .addProperty("body_java", "string", "Java statements only.")
                        .addProperty("allow_empty_on_body_error", "boolean", "optional")
                        .setRequired("javaName", "name").build()));

        t.put(createTool("remove_more_block", "Remove a custom function (More Block) from an activity by name. Must point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("name", "string", "REQUIRED More Block name to remove")
                        .addProperty("moreBlockName", "string", "Alias for name")
                        .setRequired("javaName").build()));

        t.put(createTool("register_event", "Register event listener. Must explicitly point at target activity (javaName).",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                        .addProperty("targetKind", "string", "activity|view|component")
                        .addProperty("targetId", "string", "e.g. button1, timer1, onCreate")
                        .addProperty("eventName", "string", "e.g. onClick, onTimer, initializeLogic")
                        .setRequired("javaName", "targetId", "eventName").build()));

        t.put(createTool("create_activity", "Create new Activity.",
                new ParameterBuilder()
                        .addProperty("name", "string", "optional activity name")
                        .addProperty("options", "object", "optional options")
                        .addProperty("orientation", "integer", "orientation default 0")
                        .addProperty("keyboard", "integer", "keyboard default 0")
                        .addProperty("layout_xml", "string", "optional initial layout XML")
                        .build()));

        t.put(createTool("run_project", "Compile and build the Sketchware project. MANDATORY: Call this tool when you are finished with your task to compile and verify that everything builds successfully.",
                new ParameterBuilder().build()));

        t.put(createTool("manage_build_settings", "Get or update project build configuration (Dexer, Java version, min/target SDK, View Binding, compiler flags).",
                new ParameterBuilder()
                        .addPropertyEnum("action", "string", "Optional action: 'get' or 'update' (default 'update' if settings are passed)", new String[]{"get", "update"})
                        .addPropertyEnum("dexer", "string", "Dexer compiler option ('D8' or 'Dx'). Note: D8 is required for Java 8+ features.", new String[]{"D8", "Dx"})
                        .addPropertyEnum("javaVersion", "string", "Java language version ('1.7', '1.8', '1.9', '10', '11', '17')", new String[]{"1.7", "1.8", "1.9", "10", "11", "17"})
                        .addProperty("java_ver", "string", "Alias for javaVersion")
                        .addProperty("minSdkVersion", "string", "Minimum Android SDK version (e.g. '21')")
                        .addProperty("targetSdkVersion", "string", "Target Android SDK version (e.g. '34')")
                        .addProperty("enableViewBinding", "boolean", "Enable or disable View Binding")
                        .addProperty("noWarnings", "boolean", "Suppress compiler warnings")
                        .addProperty("noHttpLegacy", "boolean", "Disable HTTP legacy library")
                        .addProperty("enableLogcat", "boolean", "Enable Logcat integration")
                        .addProperty("androidJar", "string", "Custom Android jar path")
                        .addProperty("classpath", "string", "Custom classpath")
                        .build()));

        t.put(createTool("get_build_settings", "Get current project build settings (Dexer, Java version, min/target SDK, View Binding, compiler flags).",
                new ParameterBuilder().build()));

        t.put(createTool("update_build_settings", "Update project build settings (Dexer, Java version, min/target SDK, View Binding, compiler flags).",
                new ParameterBuilder()
                        .addPropertyEnum("dexer", "string", "Dexer compiler option ('D8' or 'Dx'). Note: D8 is required for Java 8+ features.", new String[]{"D8", "Dx"})
                        .addPropertyEnum("javaVersion", "string", "Java language version ('1.7', '1.8', '1.9', '10', '11', '17')", new String[]{"1.7", "1.8", "1.9", "10", "11", "17"})
                        .addProperty("java_ver", "string", "Alias for javaVersion")
                        .addProperty("minSdkVersion", "string", "Minimum Android SDK version (e.g. '21')")
                        .addProperty("targetSdkVersion", "string", "Target Android SDK version (e.g. '34')")
                        .addProperty("enableViewBinding", "boolean", "Enable or disable View Binding")
                        .addProperty("noWarnings", "boolean", "Suppress compiler warnings")
                        .addProperty("noHttpLegacy", "boolean", "Disable HTTP legacy library")
                        .addProperty("enableLogcat", "boolean", "Enable Logcat integration")
                        .addProperty("androidJar", "string", "Custom Android jar path")
                        .addProperty("classpath", "string", "Custom classpath")
                        .build()));

        t.put(createTool("manage_resources", "Full control of project Resource Manager: list, create folders, write/read files, modify XML, rename, or delete files/folders in res directory.",
                new ParameterBuilder()
                        .addPropertyEnum("action", "string", "Action to perform", new String[]{"list", "create_folder", "write_file", "read_file", "modify_file", "rename", "delete"})
                        .addProperty("path", "string", "Relative path inside res directory, e.g. 'drawable', 'values/colors.xml', 'anim/fade_in.xml'")
                        .addProperty("content", "string", "File content for write_file")
                        .addProperty("encoding", "string", "Optional: 'text' or 'base64' (default text)")
                        .addProperty("find", "string", "Exact snippet for modify_file")
                        .addProperty("replacement", "string", "Replacement snippet for modify_file")
                        .addProperty("newName", "string", "New file or folder name for rename action")
                        .addProperty("recursive", "boolean", "Optional recursive flag for list action (default true)")
                        .setRequired("action").build()));

        t.put(createTool("list_resources", "List files and folders in the project Resource Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "Optional relative folder path, e.g. '' (root), 'drawable', 'values'")
                        .addProperty("recursive", "boolean", "Optional recursive flag (default true)")
                        .build()));

        t.put(createTool("create_resource_folder", "Create a folder in the Resource Manager (e.g. 'anim', 'menu', 'values-night', 'drawable-xxhdpi').",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative folder path to create, e.g. 'anim' or 'values-night'")
                        .setRequired("path").build()));

        t.put(createTool("write_resource_file", "Create or overwrite a file in the Resource Manager (e.g. XML values, vector drawables, menus, animations).",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'values/colors.xml' or 'anim/fade_in.xml'")
                        .addProperty("content", "string", "REQUIRED text or base64 file content")
                        .addProperty("encoding", "string", "Optional: 'text' or 'base64' (default text)")
                        .setRequired("path", "content").build()));

        t.put(createTool("read_resource_file", "Read text or base64 content of a file in the Resource Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'values/colors.xml'")
                        .setRequired("path").build()));

        t.put(createTool("modify_resource_file", "Find and replace an exact snippet in a resource file (e.g. updating colors.xml or styles.xml).",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'values/colors.xml'")
                        .addProperty("find", "string", "REQUIRED exact unique snippet from current file")
                        .addProperty("replacement", "string", "REQUIRED replacement content")
                        .setRequired("path", "find", "replacement").build()));

        t.put(createTool("rename_resource", "Rename a resource file or folder in the Resource Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED current relative path, e.g. 'anim/old_fade.xml'")
                        .addProperty("newName", "string", "REQUIRED new name, e.g. 'new_fade.xml'")
                        .setRequired("path", "newName").build()));

        t.put(createTool("delete_resource", "Delete a resource file or entire resource folder in the Resource Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative path of file or folder to delete")
                        .setRequired("path").build()));

        t.put(createTool("manage_java_files", "Full control of Java/Kotlin Manager: list, create folders, create classes/activities (.java or .kt extensions added automatically if omitted), write/read code, modify snippets, rename, or delete Java/Kotlin files.",
                new ParameterBuilder()
                        .addPropertyEnum("action", "string", "Action to perform", new String[]{"list", "create_folder", "create_file", "write_file", "read_file", "modify_file", "rename", "delete"})
                        .addProperty("path", "string", "Relative path inside files/java, e.g. 'util/Helper.java' or 'MyActivity.java'")
                        .addProperty("name", "string", "File/Class name for create_file action (e.g. 'NetworkHelper' or 'NetworkHelper.java'). Extension (.java or .kt) is appended automatically based on fileType if omitted.")
                        .addPropertyEnum("fileType", "string", "Type for create_file: 'class' (Java .java), 'activity' (Java .java), 'kt_class' (Kotlin .kt), 'kt_activity' (Kotlin .kt)", new String[]{"class", "activity", "kt_class", "kt_activity", "custom"})
                        .addProperty("content", "string", "Source code for create_file or write_file action")
                        .addProperty("find", "string", "Exact snippet for modify_file action")
                        .addProperty("replacement", "string", "Replacement code for modify_file action")
                        .addProperty("newName", "string", "New name for rename action, e.g. 'NewHelper.java' or 'NewHelper.kt'")
                        .addProperty("renameOccurrences", "boolean", "Optionally replace class name occurrences inside file on rename (default true)")
                        .addProperty("recursive", "boolean", "Optional recursive flag for list action (default true)")
                        .setRequired("action").build()));

        t.put(createTool("list_java_files", "List files and folders in the project Java/Kotlin Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "Optional relative folder path, e.g. '' (root) or 'util'")
                        .addProperty("recursive", "boolean", "Optional recursive flag (default true)")
                        .build()));

        t.put(createTool("create_java_folder", "Create a subfolder in the Java/Kotlin Manager (e.g. 'util', 'adapters', 'models').",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative folder path to create, e.g. 'util' or 'adapters'")
                        .setRequired("path").build()));

        t.put(createTool("create_java_file", "Create a Java or Kotlin class or activity file with automatic package header and templates. File extension (.java or .kt) is appended automatically based on fileType if omitted.",
                new ParameterBuilder()
                        .addProperty("name", "string", "REQUIRED class/file name (e.g. 'NetworkHelper' or 'NetworkHelper.java' or 'Utils.kt'). Extension (.java or .kt) is added automatically if omitted.")
                        .addProperty("path", "string", "Optional relative folder path, e.g. '' or 'util'")
                        .addPropertyEnum("fileType", "string", "Type of file: 'class' (Java class .java), 'activity' (Java activity .java), 'kt_class' (Kotlin class .kt), 'kt_activity' (Kotlin activity .kt)", new String[]{"class", "activity", "kt_class", "kt_activity", "custom"})
                        .addProperty("content", "string", "Optional custom source code")
                        .setRequired("name").build()));

        t.put(createTool("write_java_file", "Create or overwrite a Java or Kotlin source file.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'util/Helper.java'")
                        .addProperty("content", "string", "REQUIRED Java/Kotlin source code")
                        .setRequired("path", "content").build()));

        t.put(createTool("read_java_file", "Read source code of a Java or Kotlin file in the Java/Kotlin Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'util/Helper.java'")
                        .setRequired("path").build()));

        t.put(createTool("modify_custom_java_file", "Find and replace an exact code snippet in a custom Java/Kotlin source file in the Java/Kotlin Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative file path, e.g. 'util/Helper.java'")
                        .addProperty("find", "string", "REQUIRED exact unique code snippet from current file")
                        .addProperty("replacement", "string", "REQUIRED replacement code")
                        .setRequired("path", "find", "replacement").build()));

        t.put(createTool("rename_java_file", "Rename a Java/Kotlin file or folder, optionally replacing class name occurrences inside source code.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED current relative path, e.g. 'util/OldHelper.java'")
                        .addProperty("newName", "string", "REQUIRED new name, e.g. 'NewHelper.java'")
                        .addProperty("renameOccurrences", "boolean", "Optionally replace class name occurrences inside file (default true)")
                        .setRequired("path", "newName").build()));

        t.put(createTool("delete_java_file", "Delete a Java/Kotlin file or folder from the Java/Kotlin Manager.",
                new ParameterBuilder()
                        .addProperty("path", "string", "REQUIRED relative path of file or folder to delete")
                        .setRequired("path").build()));

        return t;
    }

    private static JSONObject createTool(String name, String description, JSONObject parameters) {
        try {
            return new JSONObject()
                .put("type", "function")
                .put("function", new JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put("parameters", parameters));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static ParameterBuilder sourceTargetRead() {
        return new ParameterBuilder()
                .addProperty("javaName", "string", "optional target activity")
                .addProperty("moreBlockName", "string", "optional More Block name")
                .addProperty("eventKey", "string", "optional event key")
                .addProperty("targetId", "string", "optional view or component ID")
                .addProperty("eventName", "string", "optional event name")
                .addProperty("query", "string", "optional keyword");
    }

    private static ParameterBuilder sourceTargetWrite() {
        return new ParameterBuilder()
                .addProperty("javaName", "string", "REQUIRED target activity, e.g. MainActivity.java")
                .addProperty("moreBlockName", "string", "optional More Block name")
                .addProperty("eventKey", "string", "optional event key")
                .addProperty("targetId", "string", "optional view or component ID")
                .addProperty("eventName", "string", "optional event name")
                .addProperty("query", "string", "optional keyword");
    }

    private static class ParameterBuilder {
        private final JSONObject properties = new JSONObject();
        private final List<String> required = new ArrayList<>();

        public ParameterBuilder addProperty(String name, String type, String description) {
            return addProperty(name, type, description, null);
        }

        public ParameterBuilder addProperty(String name, String type, String description, String itemsType) {
            try {
                JSONObject prop = new JSONObject()
                    .put("type", type)
                    .put("description", description);
                if (itemsType != null && type.equals("array")) {
                    prop.put("items", new JSONObject().put("type", itemsType));
                }
                properties.put(name, prop);
            } catch (Exception ignored) {}
            return this;
        }

        public ParameterBuilder addPropertyEnum(String name, String type, String description, String[] enumValues) {
            try {
                JSONArray enumArr = new JSONArray();
                for (String v : enumValues) enumArr.put(v);
                JSONObject prop = new JSONObject()
                    .put("type", type)
                    .put("description", description)
                    .put("enum", enumArr);
                properties.put(name, prop);
            } catch (Exception ignored) {}
            return this;
        }

        public ParameterBuilder setRequired(String... names) {
            for (String name : names) required.add(name);
            return this;
        }

        public JSONObject build() {
            try {
                return new JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", new JSONArray(required));
            } catch (Exception e) {
                return new JSONObject();
            }
        }
    }
}
