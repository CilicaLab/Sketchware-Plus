package sketchware.plus.ai.mcp;


import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

import a.a.a.jC;
import com.besome.sketch.design.DesignActivity;
import sketchware.plus.ai.mcp.mcptools.McpToolRegistry;
import sketchware.plus.ai.mcp.mcptools.McpToolOrchestrator;
import sketchware.plus.utility.FilePathUtil;

/**
 * MCP Tool Executor for Sketchware Plus:
 * Dispatches MCP tools natively through Sketchware Plus's AssistantToolRegistry
 * and ToolOrchestrator engine, adding action logging and 1-tap undo support.
 * Converted to standard MCP schema (name, description, inputSchema).
 */
public final class McpToolExecutor {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private McpToolExecutor() {
    }

    public static JsonArray listTools() {
        JsonArray result = new JsonArray();
        try {
            JSONArray nativeTools = McpToolRegistry.getAllTools();
            if (nativeTools != null) {
                for (int i = 0; i < nativeTools.length(); i++) {
                    JSONObject rawObj = nativeTools.optJSONObject(i);
                    if (rawObj == null) continue;

                    JsonObject mcpTool = new JsonObject();
                    if (rawObj.has("function")) {
                        JSONObject fn = rawObj.getJSONObject("function");
                        String toolName = fn.optString("name", "");
                        if (toolName.isEmpty()) continue;
                        mcpTool.addProperty("name", toolName);
                        mcpTool.addProperty("description", fn.optString("description", toolName));

                        JsonObject schema;
                        if (fn.has("parameters")) {
                            JsonElement paramsElement = JsonParser.parseString(fn.getJSONObject("parameters").toString());
                            schema = paramsElement.isJsonObject() ? paramsElement.getAsJsonObject() : createEmptyObjectSchema();
                        } else {
                            schema = createEmptyObjectSchema();
                        }
                        mcpTool.add("inputSchema", sanitizeToolSchema(toolName, schema));
                    } else {
                        String toolName = rawObj.optString("name", "");
                        if (toolName.isEmpty()) continue;
                        mcpTool.addProperty("name", toolName);
                        mcpTool.addProperty("description", rawObj.optString("description", toolName));
                        JsonObject schema;
                        if (rawObj.has("inputSchema")) {
                            JsonElement el = JsonParser.parseString(rawObj.getJSONObject("inputSchema").toString());
                            schema = el.isJsonObject() ? el.getAsJsonObject() : createEmptyObjectSchema();
                        } else if (rawObj.has("parameters")) {
                            JsonElement el = JsonParser.parseString(rawObj.getJSONObject("parameters").toString());
                            schema = el.isJsonObject() ? el.getAsJsonObject() : createEmptyObjectSchema();
                        } else {
                            schema = createEmptyObjectSchema();
                        }
                        mcpTool.add("inputSchema", sanitizeToolSchema(toolName, schema));
                    }
                    result.add(mcpTool);
                }
            }
        } catch (Exception ignored) {
        }

        // Append MCP safety & logging tools in standard MCP format
        result.add(createMcpToolDef("get_action_log", "Get the list of all logged MCP actions for this project with undo availability.", new JsonObject()));

        JsonObject undoProps = new JsonObject();
        JsonObject idProp = new JsonObject();
        idProp.addProperty("type", "string");
        idProp.addProperty("description", "Action ID to undo (omit to undo the latest action)");
        undoProps.add("action_id", idProp);
        result.add(createMcpToolDef("undo_action", "Undo a previous MCP action by action_id (or omit action_id to undo the latest action).", undoProps));

        return result;
    }

    private static JsonObject createEmptyObjectSchema() {
        JsonObject emptySchema = new JsonObject();
        emptySchema.addProperty("type", "object");
        emptySchema.add("properties", new JsonObject());
        return emptySchema;
    }

    /**
     * Normalizes JSON Schema definitions for strict MCP clients such as Google Gemini:
     *  - Ensures root schema is {"type": "object", "properties": {...}}
     *  - Ensures every "array" property defines an "items" schema
     *  - Ensures nested "object" properties define concrete "properties" where known
     *  - Omits empty "required": [] arrays
     */
    private static JsonObject sanitizeToolSchema(String toolName, JsonObject schema) {
        if (schema == null) return createEmptyObjectSchema();
        if (!schema.has("type")) {
            schema.addProperty("type", "object");
        }
        if (!schema.has("properties") || !schema.get("properties").isJsonObject()) {
            schema.add("properties", new JsonObject());
        }
        if (schema.has("required") && schema.get("required").isJsonArray()
                && schema.getAsJsonArray("required").size() == 0) {
            schema.remove("required");
        }

        JsonObject props = schema.getAsJsonObject("properties");
        for (String key : props.keySet()) {
            JsonElement el = props.get(key);
            if (el == null || !el.isJsonObject()) continue;
            JsonObject prop = el.getAsJsonObject();
            String type = prop.has("type") && prop.get("type").isJsonPrimitive()
                    ? prop.get("type").getAsString()
                    : "";

            if ("array".equals(type) && !prop.has("items")) {
                if (("add_variables".equals(toolName) || "add_lists".equals(toolName)) && "items".equals(key)) {
                    JsonObject itemSchema = new JsonObject();
                    itemSchema.addProperty("type", "object");
                    JsonObject itemProps = new JsonObject();
                    JsonObject nameProp = new JsonObject();
                    nameProp.addProperty("type", "string");
                    nameProp.addProperty("description", "Optional variable/list name");
                    itemProps.add("name", nameProp);
                    JsonObject typeProp = new JsonObject();
                    typeProp.addProperty("type", "string");
                    typeProp.addProperty("description", "Type (e.g. string, number, boolean, map)");
                    itemProps.add("type", typeProp);
                    itemSchema.add("properties", itemProps);
                    prop.add("items", itemSchema);
                } else if (("remove_variables".equals(toolName) || "remove_lists".equals(toolName))
                        && ("items".equals(key) || "names".equals(key) || "variableNames".equals(key) || "listNames".equals(key))) {
                    JsonObject fallbackItem = new JsonObject();
                    fallbackItem.addProperty("type", "string");
                    prop.add("items", fallbackItem);
                } else if ("add_more_block".equals(toolName) && "params".equals(key)) {
                    JsonObject itemSchema = new JsonObject();
                    itemSchema.addProperty("type", "object");
                    JsonObject itemProps = new JsonObject();
                    JsonObject nameProp = new JsonObject();
                    nameProp.addProperty("type", "string");
                    nameProp.addProperty("description", "Parameter name");
                    itemProps.add("name", nameProp);
                    JsonObject typeProp = new JsonObject();
                    typeProp.addProperty("type", "string");
                    typeProp.addProperty("description", "Parameter type (string, number, boolean, map, list string, list map, view)");
                    itemProps.add("type", typeProp);
                    itemSchema.add("properties", itemProps);
                    prop.add("items", itemSchema);
                } else {
                    JsonObject fallbackItem = new JsonObject();
                    fallbackItem.addProperty("type", "string");
                    prop.add("items", fallbackItem);
                }
            } else if ("object".equals(type) && !prop.has("properties")) {
                JsonObject nestedProps = new JsonObject();
                if ("create_activity".equals(toolName) && "options".equals(key)) {
                    String[] flags = {"toolbar", "fullscreen", "drawer", "fab"};
                    for (String flag : flags) {
                        JsonObject bProp = new JsonObject();
                        bProp.addProperty("type", "boolean");
                        nestedProps.add(flag, bProp);
                    }
                }
                prop.add("properties", nestedProps);
            }
        }
        return schema;
    }

    public static String resolveActiveScId(String configuredScId) {
        if (DesignActivity.activeInstance != null && DesignActivity.activeInstance.get() != null) {
            String activeDesignScId = DesignActivity.sc_id;
            if (activeDesignScId != null && !activeDesignScId.trim().isEmpty()) {
                return activeDesignScId;
            }
        }
        String serverActive = McpServer.getInstance().getActiveScId();
        String candidate = (configuredScId != null && !configuredScId.trim().isEmpty() && !"system".equalsIgnoreCase(configuredScId))
                ? configuredScId : serverActive;

        if (candidate != null && !candidate.trim().isEmpty() && !"system".equalsIgnoreCase(candidate)) {
            try {
                File resDir = new File(new FilePathUtil().getPathResource(candidate));
                if (resDir.getParentFile() != null && resDir.getParentFile().exists()) {
                    return candidate;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public static JsonObject execute(String scId, String toolName, JsonObject args) {
        if (args == null) args = new JsonObject();
        try {
            boolean isProjectIndependent = "web_search".equals(toolName)
                    || "read_url".equals(toolName)
                    || "get_device_info".equals(toolName)
                    || "search_chat_history".equals(toolName)
                    || "list_projects".equals(toolName)
                    || "open_project".equals(toolName)
                    || "get_current_project".equals(toolName);

            String activeScId = resolveActiveScId(scId);

            if (!isProjectIndependent && (activeScId == null || activeScId.trim().isEmpty())) {
                String errMsg = "Error: No project is currently active or open in Sketchware Plus. Please use the 'list_projects' tool to view available projects on device, and 'open_project' to select or open a project.";
                return toolTextResult(errMsg, true);
            }

            String targetScId = activeScId != null ? activeScId : (scId != null ? scId : "");

            if ("get_action_log".equals(toolName)) {
                List<McpLog.Entry> entries = McpLog.getEntries(targetScId);
                McpLog.record(targetScId, toolName, "Read action log", null, true, null);
                return toolTextResult(GSON.toJson(entries), false);
            }

            if ("undo_action".equals(toolName)) {
                String actionId = args.has("action_id") ? args.get("action_id").getAsString() : null;
                String err = McpLog.undo(targetScId, actionId);
                boolean ok = err == null;
                String msg = ok ? "Action undone successfully" : err;
                McpLog.record(targetScId, toolName, msg, null, ok, err);
                DesignActivity.refreshCurrentCanvas(targetScId);
                return toolTextResult(GSON.toJson(mapOf("success", ok, "result", msg)), !ok);
            }

            McpToolOrchestrator orchestrator = new McpToolOrchestrator(targetScId);
            JSONObject jsonArgs = new JSONObject(args.toString());
            String output = orchestrator.dispatchTool(toolName, jsonArgs);

            McpLog.record(targetScId, toolName, "Executed tool: " + toolName, null, true, null);
            DesignActivity.refreshCurrentCanvas(targetScId);
            return toolTextResult(output, false);
        } catch (Throwable t) {
            String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            McpLog.record(scId, toolName, "Error: " + msg, null, false, msg);
            JsonObject errJson = new JsonObject();
            errJson.addProperty("success", false);
            errJson.addProperty("error", msg);
            return toolTextResult(GSON.toJson(errJson), true);
        }
    }



    private static JsonObject createMcpToolDef(String name, String description, JsonObject properties) {
        JsonObject tool = new JsonObject();
        tool.addProperty("name", name);
        tool.addProperty("description", description);

        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", properties);
        tool.add("inputSchema", schema);
        return tool;
    }

    private static JsonObject toolTextResult(String text, boolean isError) {
        JsonObject res = new JsonObject();
        JsonArray content = new JsonArray();
        JsonObject item = new JsonObject();
        item.addProperty("type", "text");
        item.addProperty("text", text);
        content.add(item);
        res.add("content", content);
        if (isError) {
            res.addProperty("isError", true);
        }
        return res;
    }

    private static JsonObject mapOf(Object... kvs) {
        JsonObject obj = new JsonObject();
        for (int i = 0; i < kvs.length - 1; i += 2) {
            String key = String.valueOf(kvs[i]);
            Object val = kvs[i + 1];
            if (val instanceof Boolean) obj.addProperty(key, (Boolean) val);
            else if (val instanceof Number) obj.addProperty(key, (Number) val);
            else obj.addProperty(key, String.valueOf(val));
        }
        return obj;
    }
}
