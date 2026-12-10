package sketchware.plus.ai.mcp;

import com.besome.sketch.beans.ProjectFileBean;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import a.a.a.jC;
import com.besome.sketch.design.DesignActivity;
import sketchware.plus.ai.AssistantToolRegistry;
import sketchware.plus.ai.SkAssistantFragment;
import sketchware.plus.ai.ToolOrchestrator;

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
            JSONArray nativeTools = AssistantToolRegistry.getAllTools();
            if (nativeTools != null) {
                for (int i = 0; i < nativeTools.length(); i++) {
                    JSONObject rawObj = nativeTools.optJSONObject(i);
                    if (rawObj == null) continue;

                    JsonObject mcpTool = new JsonObject();
                    if (rawObj.has("function")) {
                        JSONObject fn = rawObj.getJSONObject("function");
                        mcpTool.addProperty("name", fn.optString("name", ""));
                        mcpTool.addProperty("description", fn.optString("description", ""));

                        if (fn.has("parameters")) {
                            JsonElement paramsElement = JsonParser.parseString(fn.getJSONObject("parameters").toString());
                            mcpTool.add("inputSchema", paramsElement);
                        } else {
                            JsonObject emptySchema = new JsonObject();
                            emptySchema.addProperty("type", "object");
                            emptySchema.add("properties", new JsonObject());
                            mcpTool.add("inputSchema", emptySchema);
                        }
                    } else {
                        mcpTool.addProperty("name", rawObj.optString("name", ""));
                        mcpTool.addProperty("description", rawObj.optString("description", ""));
                        if (rawObj.has("inputSchema")) {
                            mcpTool.add("inputSchema", JsonParser.parseString(rawObj.getJSONObject("inputSchema").toString()));
                        } else if (rawObj.has("parameters")) {
                            mcpTool.add("inputSchema", JsonParser.parseString(rawObj.getJSONObject("parameters").toString()));
                        } else {
                            JsonObject emptySchema = new JsonObject();
                            emptySchema.addProperty("type", "object");
                            emptySchema.add("properties", new JsonObject());
                            mcpTool.add("inputSchema", emptySchema);
                        }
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

    public static JsonObject execute(String scId, String toolName, JsonObject args) {
        if (args == null) args = new JsonObject();
        try {
            if ("get_action_log".equals(toolName)) {
                List<McpLog.Entry> entries = McpLog.getEntries(scId);
                McpLog.record(scId, toolName, "Read action log", null, true, null);
                return toolTextResult(GSON.toJson(entries), false);
            }

            if ("undo_action".equals(toolName)) {
                String actionId = args.has("action_id") ? args.get("action_id").getAsString() : null;
                String err = McpLog.undo(scId, actionId);
                boolean ok = err == null;
                String msg = ok ? "Action undone successfully" : err;
                McpLog.record(scId, toolName, msg, null, ok, err);
                DesignActivity.refreshCurrentCanvas(scId);
                return toolTextResult(GSON.toJson(mapOf("success", ok, "result", msg)), !ok);
            }

            // Create orchestrator context for scId
            SkAssistantFragment dummyFrag = new SkAssistantFragment();
            dummyFrag.scId = scId;
            dummyFrag.projectFile = resolveProjectFile(scId, args);
            dummyFrag.initializeSpecialists();

            ToolOrchestrator orchestrator = new ToolOrchestrator(dummyFrag);
            JSONObject jsonArgs = new JSONObject(args.toString());
            String output = orchestrator.dispatchTool(toolName, jsonArgs);

            McpLog.record(scId, toolName, "Executed tool: " + toolName, null, true, null);
            DesignActivity.refreshCurrentCanvas(scId);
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

    private static ProjectFileBean resolveProjectFile(String scId, JsonObject args) {
        try {
            if (jC.b(scId) == null || jC.b(scId).b() == null || jC.b(scId).b().isEmpty()) {
                jC.b(scId, false);
                jC.a(scId, false);
                jC.c(scId, false);
            }
            List<ProjectFileBean> activities = jC.b(scId).b();
            List<ProjectFileBean> customViews = jC.b(scId).c();

            String targetName = "";
            if (args != null) {
                if (args.has("xmlName") && !args.get("xmlName").isJsonNull()) targetName = args.get("xmlName").getAsString();
                else if (args.has("javaName") && !args.get("javaName").isJsonNull()) targetName = args.get("javaName").getAsString();
                else if (args.has("name") && !args.get("name").isJsonNull()) targetName = args.get("name").getAsString();
                else if (args.has("xml") && !args.get("xml").isJsonNull()) targetName = args.get("xml").getAsString();
                else if (args.has("file") && !args.get("file").isJsonNull()) targetName = args.get("file").getAsString();
            }

            if (targetName != null && !targetName.trim().isEmpty()) {
                String lower = targetName.trim().toLowerCase();
                if (activities != null) {
                    for (ProjectFileBean pfb : activities) {
                        if (pfb.getXmlName().toLowerCase().contains(lower) || pfb.getJavaName().toLowerCase().contains(lower)) {
                            return pfb;
                        }
                    }
                }
                if (customViews != null) {
                    for (ProjectFileBean pfb : customViews) {
                        if (pfb.getXmlName().toLowerCase().contains(lower) || pfb.getJavaName().toLowerCase().contains(lower)) {
                            return pfb;
                        }
                    }
                }
            }

            if (activities != null && !activities.isEmpty()) {
                return activities.get(0);
            }
        } catch (Exception ignored) {
        }
        return null;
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
