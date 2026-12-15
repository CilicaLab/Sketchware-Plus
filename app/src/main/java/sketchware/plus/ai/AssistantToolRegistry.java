package sketchware.plus.ai;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Defines the schemas for all tools available to the SK Assistant.
 * These follow the OpenAI tool calling format.
 */
public class AssistantToolRegistry {

    /**
     * @return A JSONArray of all tool definitions for the AI request.
     */
    public static JSONArray getAllTools() {
        JSONArray t = new JSONArray();

        t.put(createTool("web_search", "Search web (DuckDuckGo)",
                new ParameterBuilder().addProperty("query", "string", "query").setRequired("query").build()));

        t.put(createTool("read_url", "Fetch URL content",
                new ParameterBuilder().addProperty("url", "string", "full URL").setRequired("url").build()));

        t.put(createTool("list_files", "List project Java/Kotlin/XML files",
                new ParameterBuilder().build()));

        t.put(createTool("find_files", "Find files by name",
                new ParameterBuilder().addProperty("query", "string", "name or part").setRequired("query").build()));

        t.put(createTool("get_layout_xml", "Read layout XML (full or section by viewId, query, or line range)",
                new ParameterBuilder()
                        .addProperty("viewId", "string", "optional specific view ID to inspect, e.g. 'btn_save' or 'tv_title'")
                        .addProperty("id", "string", "alias for viewId")
                        .addProperty("query", "string", "optional tag/keyword search, e.g. 'TextView' or 'textColor'")
                        .addProperty("line", "integer", "optional 1-based start line number to inspect")
                        .addProperty("end_line", "integer", "optional 1-based end line number")
                        .build()));

        t.put(createTool("update_layout_xml", "Create/modify activity layout views (never manifest)",
                new ParameterBuilder()
                        .addProperty("xml", "string", "Full layout XML for a rewrite. Alternatively supply find and replacement.")
                        .addProperty("find", "string", "Exact unique snippet from the current layout")
                        .addProperty("replacement", "string", "New XML for that snippet, or empty to remove it")
                        .addProperty("summary", "string", "what changed")
                        .setRequired("summary").build()));

        // Disabled to hide full manifest reading from AI. Kept for future enablement if needed.
        // t.put(createTool("get_manifest_xml", "Read section or full AndroidManifest.xml", ...));

        t.put(createTool("find_manifest_entries", "Search AndroidManifest.xml for permissions, activities, services, tags, or specific line numbers/ranges (e.g. '4', 'line 4', or '4-10')",
                new ParameterBuilder()
                        .addProperty("query", "string", "keyword/tag/permission or line number/range e.g. '4', 'line 4', '4-10'")
                        .addProperty("line", "integer", "optional specific line number to inspect (1-based)")
                        .addProperty("end_line", "integer", "optional end line number for line range")
                        .build()));

        t.put(createTool("add_java_imports", "Add imports to activity",
                new ParameterBuilder()
                        .addProperty("packages", "array", "e.g. [\"java.util.List\"]", "string")
                        .addProperty("javaName", "string", "optional file, e.g. MainActivity.java")
                        .setRequired("packages").build()));

        t.put(createTool("read_source_blocks", "Read block IDs and their exact Java text in one event or More Block", sourceTarget().build()));
        t.put(createTool("add_source_code", "Append a new Add source directly block to the event's main chain", sourceTarget()
                .addProperty("code", "string", "Java statements. Invoke More Blocks as _name(...).")
                .setRequired("code").build()));
        t.put(createTool("edit_source_block", "Edit one existing source block in place. Read its ID and code first.", sourceTarget()
                .addProperty("blockId", "string", "ID from read_source_blocks for the same event")
                .addProperty("find", "string", "Exact unique text, or the complete current block text")
                .addProperty("replacement", "string", "Replacement Java, or empty to remove the matched text")
                .setRequired("blockId", "find", "replacement").build()));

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

        t.put(createTool("modify_java_file", "Patch Java/Kotlin source file (never AndroidManifest.xml or layout XMLs)",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "target file, e.g. MainActivity.java")
                        .addProperty("reference", "string", "EXACT anchor line")
                        .addProperty("command", "string", "insert|add|replace|find-replace")
                        .addProperty("inputCode", "string", "new code")
                        .addProperty("distance", "integer", "offset from anchor, default 0")
                        .addProperty("front", "integer", "lines to delete before anchor")
                        .addProperty("back", "integer", "lines to delete after anchor")
                        .setRequired("javaName", "reference", "command", "inputCode").build()));

        t.put(createTool("list_java_commands", "List all registered Java commands in the Java Command Manager for this project.",
                new ParameterBuilder().build()));

        t.put(createTool("edit_java_command", "Edit an existing Java command in the Java Command Manager by 0-based index.",
                new ParameterBuilder()
                        .addProperty("index", "integer", "REQUIRED 0-based index of the Java command to edit")
                        .addProperty("javaName", "string", "Target Java file, e.g. 'MainActivity.java'")
                        .addProperty("reference", "string", "EXACT anchor line in source code")
                        .addPropertyEnum("command", "string", "Command type", new String[]{"insert", "add", "replace", "find-replace", "find-replace-first", "find-replace-all"})
                        .addProperty("inputCode", "string", "Code to insert or replace")
                        .addProperty("distance", "integer", "Optional offset distance from anchor line (default 0)")
                        .addProperty("front", "integer", "Optional lines to delete before anchor line (default 0)")
                        .addProperty("back", "integer", "Optional lines to delete after anchor line (default 0)")
                        .setRequired("index", "javaName", "reference", "command", "inputCode").build()));

        t.put(createTool("delete_java_command", "Delete a Java command from the Java Command Manager by 0-based index.",
                new ParameterBuilder()
                        .addProperty("index", "integer", "REQUIRED 0-based index of command to delete")
                        .setRequired("index").build()));

        t.put(createTool("clear_java_commands", "Clear all commands from the Java Command Manager for this project.",
                new ParameterBuilder().build()));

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

        t.put(createTool("add_manifest_permission", "Add manifest permission via SketchwareManifestAiHelper",
                new ParameterBuilder().addProperty("permission", "string", "e.g. android.permission.CAMERA")
                        .setRequired("permission").build()));

        t.put(createTool("add_sketchware_component", "Add non-UI Sketchware component (e.g. Intent, SharedPreferences, Timer, FirebaseAuth, Camera, FilePicker). DO NOT use for UI widgets or layout views (TextView, Button, etc.). Note: Firebase components require Firebase library to be enabled in project settings first.",
                new ParameterBuilder()
                        .addProperty("type", "integer", "type ID or non-UI component query (e.g. 2, 'sharedpref', 'timer')")
                        .addProperty("componentType", "string", "optional non-UI component query or name (e.g. 'sharedpref', 'fauth')")
                        .addProperty("id", "string", "optional name/prefix, auto-generated if empty")
                        .addProperty("count", "integer", "optional batch count, default 1")
                        .addProperty("javaName", "string", "optional activity, e.g. MainActivity.java")
                        .build()));

        t.put(createTool("remove_sketchware_component", "Remove a non-UI Sketchware component (Intent, Timer, SharedPreferences, etc.) from an activity",
                new ParameterBuilder()
                        .addProperty("componentId", "string", "ID or query of non-UI component to remove, e.g. sharedpref1, timer1, fauth")
                        .addProperty("javaName", "string", "optional target activity, e.g. MainActivity.java")
                        .setRequired("componentId").build()));

        t.put(createTool("search_components", "Search non-UI component types by query string (e.g. 'firebase', 'timer', 'picker'). DO NOT use for layout views or XML widgets",
                new ParameterBuilder()
                        .addProperty("query", "string", "search query for non-UI components, e.g. 'firebase', 'timer'")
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
                        .addProperty("startIndex", "integer", "optional start index, negative = from recent (e.g. -15)")
                        .build()));

        t.put(createTool("get_project_structure", "Inspect project structure summary or specific category (summary|views|components|events|more_blocks|variables|lists|activities)",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity, e.g. MainActivity.java")
                        .addPropertyEnum("category", "string", "optional category: summary (default compact overview), views, components, events, more_blocks, variables, lists, activities",
                                new String[]{"summary", "views", "components", "events", "more_blocks", "variables", "lists", "activities"})
                        .addProperty("section", "string", "alias for category")
                        .build()));

        t.put(createTool("add_variables", "Add variables to activity",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity")
                        .addProperty("items", "array", "e.g. [{\"name\":\"count\",\"type\":\"number\"}]; name optional, auto-generated")
                        .setRequired("items").build()));

        t.put(createTool("add_lists", "Add lists (ListInt, ListString, ListMap) to activity",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity")
                        .addProperty("items", "array", "e.g. [{\"name\":\"userList\",\"type\":\"string\"}]; name optional, auto-generated")
                        .setRequired("items").build()));

        t.put(createTool("add_more_block", "Create More Block (custom function). 'body_java' is added via 'Add source directly' block",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity")
                        .addProperty("name", "string", "More Block name without the generated underscore prefix (e.g. 'toast', NOT '_toast'). Note: In Java code this is invoked as _name(...)")
                        .addProperty("params", "array", "optional; strings or {name, type} (string|number|boolean|map|list string|list map|view), default string")
                        .addPropertyEnum("returnType", "string", "optional", new String[]{"void", "string", "number", "boolean", "map", "list string", "list map", "view"})
                        .addProperty("body_java", "string", "Java statements only. Refer to parameter name as _name. Return a compatible value for non-void functions. IMPORTANT: When calling this or another More Block in Java, always prefix the method name with an underscore '_' (e.g. _toast(...) instead of toast(...)).")
                        .addProperty("allow_empty_on_body_error", "boolean", "optional, default false")
                        .setRequired("name").build()));

        t.put(createTool("register_event", "Register activity/view/component event listener, returns eventKey",
                new ParameterBuilder()
                        .addProperty("javaName", "string", "optional activity")
                        .addProperty("targetKind", "string", "activity|view|component (auto-detected if omitted)")
                        .addProperty("targetId", "string", "e.g. button1, timer1, onCreate")
                        .addProperty("eventName", "string", "e.g. onClick, onTimer, initializeLogic")
                        .setRequired("targetId", "eventName").build()));

        t.put(createTool("create_activity", "Create new Activity",
                new ParameterBuilder()
                        .addProperty("name", "string", "optional, no .java, auto-generated if empty")
                        .addProperty("options", "object", "optional: {toolbar, fullscreen, drawer, fab} booleans")
                        .addProperty("orientation", "integer", "0=portrait, 1=landscape, 2=both (default 0)")
                        .addProperty("keyboard", "integer", "0=unspecified, 1=visible, 2=hidden (default 0)")
                        .addProperty("layout_xml", "string", "optional initial layout XML")
                        .build()));

        t.put(createTool("run_project", "Compile and build the Sketchware project silently, returning build success status and summarized error logs if compilation fails",
                new ParameterBuilder().build()));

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

    /**
     * Helper to build the 'parameters' object for tools.
     */
    private static ParameterBuilder sourceTarget() {
        return new ParameterBuilder()
                .addProperty("javaName", "string", "optional file, e.g. MainActivity.java")
                .addProperty("moreBlockName", "string", "optional More Block name (e.g. 'toast' or '_toast')")
                .addProperty("eventKey", "string", "optional event key, e.g. onCreate_initializeLogic, button1_onClick, net_onResponse, auth_onSignInUserComplete, <funcName>_moreBlock")
                .addProperty("targetId", "string", "optional view or component ID, e.g. button1, net, fauth")
                .addProperty("eventName", "string", "optional event name, e.g. onClick, onResponse, onChildAdded")
                .addProperty("query", "string", "optional keyword or code snippet to filter source blocks or search across all events");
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
