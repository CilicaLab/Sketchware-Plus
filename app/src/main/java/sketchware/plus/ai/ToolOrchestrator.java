package sketchware.plus.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.besome.sketch.beans.ComponentBean;
import com.besome.sketch.beans.ProjectFileBean;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import a.a.a.eC;
import a.a.a.jC;
import a.a.a.yq;
import mod.hilal.saif.components.ComponentsHandler;
import sketchware.plus.ai.specialists.ComponentSpecialist;
import sketchware.plus.utility.HapticManager;
import sketchware.plus.utility.SketchwareUtil;

/**
 * The core engine of the autonomous SK Assistant.
 * Handles the "Thought -> Tool Call -> Execution -> Result" loop with optimized execution.
 * <p>
 * Improvements:
 * - ToolExecutor runs read-only tools in parallel for speed
 * - Tool results are cached to avoid redundant API calls
 * - Adaptive rate limiting adjusts delays based on tool type
 * - Execution metrics help AI make smarter decisions
 */
public class ToolOrchestrator {

    private final SkAssistantFragment fragment;
    private final Context context;
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ToolExecutor toolExecutor;
    
    private static final int MAX_ITERATIONS = Integer.MAX_VALUE;
    private static final int MAX_DUPLICATE_TOOL_CALLS = 7;
    private int iterationCount = 0;
    private boolean isCanceled = false;
    
    private String baseSystemPrompt = null;
    private String lastAssistantMessage = "";
    private ExecutionMetrics executionMetrics = new ExecutionMetrics();
    private String lastToolName = null;
    private String lastToolArgs = null;
    private int duplicateToolCallCount = 0;

    public ToolOrchestrator(SkAssistantFragment fragment) {
        this.fragment = fragment;
        this.context = (fragment != null && fragment.getContext() != null)
                ? fragment.getContext()
                : sketchware.plus.SketchApplication.getContext();
        this.toolExecutor = new ToolExecutor(this);
    }

    public SkAssistantFragment getFragment() {
        return fragment;
    }

    public Context getContext() {
        return context;
    }

    /**
     * Starts the autonomous session with the user's prompt.
     */
    public void start(String userPrompt) {
        if (fragment != null) {
            fragment.log("ToolOrchestrator.start - userPrompt: " + userPrompt);
        }
        iterationCount = 0;
        isCanceled = false;
        executionMetrics = new ExecutionMetrics();
        lastAssistantMessage = "";
        baseSystemPrompt = null;  // Reset for fresh build
        lastToolName = null;
        lastToolArgs = null;
        duplicateToolCallCount = 0;

        // Start a fresh history for this specific request only to prevent context distraction
        JSONArray freshSessionHistory = new JSONArray();
        try {
            JSONObject userMsg = new JSONObject();
            userMsg.put("role", "user");
            userMsg.put("content", userPrompt);
            freshSessionHistory.put(userMsg);
        } catch (JSONException ignored) {}

        executeLoop(freshSessionHistory);
    }

    public void cancel() {
        if (fragment != null) {
            fragment.log("ToolOrchestrator.cancel called");
            fragment.setStatus(null);
        }
        isCanceled = true;
        AiClient.cancelCurrentRequest();
    }

    public boolean isCanceled() {
        return isCanceled;
    }

    private void executeLoop(JSONArray chatHistory) {
        if (fragment != null) {
            fragment.log("ToolOrchestrator.executeLoop - iteration: " + iterationCount);
        }
        if (isCanceled) return;
        
        if (iterationCount >= MAX_ITERATIONS) {
            fragment.setStatus("Reasoning limit reached (" + MAX_ITERATIONS + " iterations). Summarizing progress...");

            // Prepare history for summary generation by appending a summary request prompt
            JSONArray summaryHistory = new JSONArray();
            for (int i = 0; i < chatHistory.length(); i++) {
                try {
                    summaryHistory.put(chatHistory.getJSONObject(i));
                } catch (JSONException ignored) {}
            }

            try {
                JSONObject summaryPrompt = new JSONObject();
                summaryPrompt.put("role", "user");
                summaryPrompt.put("content", "Reasoning limit reached (" + MAX_ITERATIONS + "/" + MAX_ITERATIONS + " iterations). Summarize concisely everything that has been accomplished so far, including files, layouts, or settings modified, and what remains to be done. Do NOT attempt to call any tools.");
                summaryHistory.put(summaryPrompt);
            } catch (JSONException ignored) {}

            String summarySystemPrompt = baseSystemPrompt != null ? baseSystemPrompt : buildBaseSystemPrompt();
            summarySystemPrompt += "\n\nIMPORTANT: You have reached the maximum reasoning iteration limit. Summarize all accomplishments and changes made so far. Do NOT call any tools.";

            // Execute a final summary call with tools = null so the LLM responds with a text summary
            AiClient.askAi(context, summarySystemPrompt, summaryHistory, AiClient.AiTemperatureType.ASSISTANT_MODE, null, new AiClient.AiCallback() {
                @Override
                public void onSuccess(String response, int promptTokens, int completionTokens, int totalTokens) {
                    executionMetrics.recordApiCall(promptTokens, completionTokens, totalTokens);
                    mainHandler.post(() -> {
                        fragment.updateTokenUsage(promptTokens, completionTokens, totalTokens);
                        fragment.addSystemMessage(" Reasoning limit reached (" + MAX_ITERATIONS + "/" + MAX_ITERATIONS + " iterations).\n\nSummary of accomplishments:\n" + response);
                        fragment.setStatus(null);
                    });
                }

                @Override
                public void onError(String error) {
                    mainHandler.post(() -> {
                        fragment.setStatus(null);
                        fragment.addSystemMessage(" Reasoning limit reached (" + MAX_ITERATIONS + "/" + MAX_ITERATIONS + " iterations).\n" + executionMetrics.summary());
                    });
                }

                @Override
                public void onSuccess(String response) {
                    onSuccess(response, 0, 0, 0);
                }
            });
            return;
        }

        iterationCount++;
        fragment.setStatus("Picturing...");

        // Build base system prompt once and cache it
        if (baseSystemPrompt == null) {
            baseSystemPrompt = buildBaseSystemPrompt();
        }
        
        // Add dynamic metrics context
        String metricsContext = buildMetricsContext();
        String projectStateSummary = buildProjectStateSummary(chatHistory);
        String finalSystemPrompt = baseSystemPrompt + metricsContext + "\n\nPROJECT STATE SUMMARY:\n" + projectStateSummary;

        // Prune older large tool outputs in history to remain within rate limits (ITPM / TPM limits)
        pruneHistory(chatHistory);

        JSONArray tools = AssistantToolRegistry.getAllTools();

        AiClient.askAi(context, finalSystemPrompt, chatHistory, AiClient.AiTemperatureType.ASSISTANT_MODE, tools, new AiClient.AiCallback() {
            @Override
            public void onChunk(String chunk) {
                if (isCanceled || chunk == null || chunk.isEmpty()) return;
                mainHandler.post(() -> {
                    if (isCanceled) return;
                    if (fragment != null) {
                        fragment.appendAssistantChunk(chunk);
                    }
                });
            }

            @Override
            public void onSuccess(String response, int promptTokens, int completionTokens, int totalTokens, String finishReason) {
                if (isCanceled) return;
                lastAssistantMessage = response;
                executionMetrics.recordApiCall(promptTokens, completionTokens, totalTokens);

                if ("length".equals(finishReason)) {
                    try {
                        JSONObject assistantMsg = new JSONObject();
                        assistantMsg.put("role", "assistant");
                        assistantMsg.put("content", response);
                        chatHistory.put(assistantMsg);

                        JSONObject continuePrompt = new JSONObject();
                        continuePrompt.put("role", "user");
                        continuePrompt.put("content", "Your previous response was cut off due to max output length limit. Continue writing from the exact character/word where you stopped. Do NOT repeat what you already wrote.");
                        chatHistory.put(continuePrompt);

                        mainHandler.post(() -> {
                            if (isCanceled) return;
                            fragment.setStatus("Continuing text generation...");
                            executeLoop(chatHistory);
                        });
                        return;
                    } catch (JSONException ignored) {}
                }

                mainHandler.post(() -> {
                    if (isCanceled) return;
                    fragment.updateTokenUsage(promptTokens, completionTokens, totalTokens);
                    fragment.addAssistantMessage(response);
                    fragment.finishAiRun();
                });
            }

            @Override
            public void onToolCall(JSONArray toolCalls, String thought, int promptTokens, int completionTokens, int totalTokens) {
                if (isCanceled) return;
                executionMetrics.recordApiCall(promptTokens, completionTokens, totalTokens);
                
                mainHandler.post(() -> {
                    if (isCanceled) return;
                    fragment.updateTokenUsage(promptTokens, completionTokens, totalTokens);
                    if (thought != null && !thought.trim().isEmpty()) {
                        fragment.setStatus(thought.trim());
                    }
                    handleToolCalls(toolCalls, thought, chatHistory);
                });
            }

            @Override
            public void onError(String error) {
                mainHandler.post(() -> {
                    fragment.finishAiRun();
                    if (!isCanceled && !"Canceled".equals(error)) {
                        fragment.restoreFailedPromptToEditText(error);
                        fragment.addSystemMessage("Error: " + error);
                    }
                });
            }

            @Override
            public void onRetry(int retryCount, long delayMillis) {
                mainHandler.post(() -> {
                    if (isCanceled) return;
                    SharedPreferences aiPref = fragment.getContext() != null ? fragment.getContext().getSharedPreferences("P12", Context.MODE_PRIVATE) : null;
                    String model = aiPref != null ? aiPref.getString("P12I5", "AI") : "AI";
                    if (model == null || model.isEmpty()) model = "AI";

                    final String finalModel = model;
                    final long totalSeconds = Math.max(1L, delayMillis / 1000L);
                    fragment.setStatus(finalModel + " is truncating... 1s");
                    for (int sec = 1; sec <= totalSeconds; sec++) {
                        final int currentSec = sec;
                        mainHandler.postDelayed(() -> {
                            if (!isCanceled) {
                                fragment.setStatus(finalModel + " is generating... " + currentSec + "s");
                            }
                        }, currentSec * 1000L);
                    }
                });
            }

            @Override
            public void onModelSwitched(String newModel) {
                mainHandler.post(() -> {
                    fragment.updateCurrentModelBadge();

                   /* fragment.addSystemMessage("Rate limit reached (>10s). Switched active model to " + newModel);***/
                });
            }

            @Override
            public void onSuccess(String response) {
                onSuccess(response, 0, 0, 0);
            }
        });
    }

    private String buildBaseSystemPrompt() {
        if (fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider) {
            SkAssistantDialog.CodeEditorProvider p = (SkAssistantDialog.CodeEditorProvider) fragment.getActivity();
            boolean isManifest = "AndroidManifest.xml".equalsIgnoreCase(p.getFileName());
            return "You're SK Assistant, editing " + p.getFileName() + " in Sketchware Plus's code editor.\n" +
                    (isManifest ? "Use find_manifest_entries to read the manifest.\n"
                            : "Current file:\n" + p.getCodeText() + "\n\n") +
                    "If the user is just chatting, reply normally. " +
                    "Small layout change: update_layout_xml (find + replacement). Full layout: xml. " +
                    "Java/manifest: use their own tools. " +
                    "search_chat_history only if you need earlier context. " +
                    "Only use given tools, never repeat a successful call, end with a short summary.\n" +
                    "Always keep the 'package <name>;' line at the top of Java/Kotlin files.";
        }
        boolean isViewBindingEnabled = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                new mod.hey.studios.project.ProjectSettings(fragment.scId).getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
        );
        String vbRule = isViewBindingEnabled
                ? "- View Binding is ENABLED for this project: in Java/Kotlin code and events, reference UI views as 'binding.viewId' (e.g. binding.btnSave, binding.tvTitle, binding.Drawer) instead of direct findViewById or _drawer.\n"
                : "- View Binding is DISABLED for this project: in Java/Kotlin code and events, reference UI views using standard view IDs / _drawer / findViewById.\n";

        return "You're SK Assistant, helping with Sketchware Plus project " + fragment.scId +
                " (" + fragment.projectFile.getJavaName() + ").\n\n" +
                "If the user is just chatting or asking advice, reply normally. " +
                "For project work, inspect first (get_layout_xml, view_file_outline, list_methods, find_manifest_entries, list_files, find_files, grep_code, search_components), " +
                "reuse what you found. " +
                "search_chat_history only if you need earlier context. Only use given tools.\n\n" +
                "Rules:\n" +
                vbRule +
                "- Layout: read with get_layout_xml (optionally use viewId, query, or line range to read specific layout sections). Small edits: update_layout_xml with an exact, unique find + replacement. Structural rewrites: full xml. Keep existing IDs.\n" +
                "- Manifest: read with find_manifest_entries, edit with modify_manifest_xml (find + replacement).\n" +
                "- UI widgets/views (TextView, Button, EditText, LinearLayout, RecyclerView, CardView, custom views) = Layout XML only. " +
                "Headless components (SharedPreferences, Intent, Timer, FirebaseAuth, RequestNetwork, Camera, FilePicker, Dialog, etc.) = add_sketchware_component, remove_sketchware_component, search_components. Never mix them up. Use search_components for component queries, not web search.\n" +
                "- toggle_local_library: local libs only, exact folder name (with version) from AVAILABLE LOCAL LIBRARIES. Built-in libs are read-only.\n" +
                "- Tool args must be strict valid JSON, never raw XML tags.\n" +
                "- Never repeat a successful tool call. Do it once, then reply.\n" +
                "- Refuse anything destructive, out of scope, or likely to corrupt the project, and say why.\n\n" +
                "Naming: if the user doesn't name a new variable/list/activity/component, leave the name empty (auto-generated).\n\n" +
                "More Blocks: create signature + body together with add_more_block, name WITHOUT the leading underscore (e.g. 'toast'). " +
                "Sketchware generates them as '_name(...)', so in Java always call with the underscore: _toast(\"msg\"); never toast(\"msg\");.\n\n" +
                "Java: add_source_code for new blocks. To change existing code, read_source_blocks then edit_source_block with its ID and an exact unique snippet. " +
                "View/component events: 'eventKey' (e.g. button1_onClick, net_onResponse) or 'targetId' + 'eventName'. " +
                "More Blocks: 'moreBlockName'. onCreate: 'onCreate_initializeLogic' or empty eventKey.\n\n" +
                "When done, give a short summary and stop calling tools.";
    }

    private String buildMetricsContext() {
        return "\n\nIter " + iterationCount + "/" + MAX_ITERATIONS +
                ", tokens used: " + executionMetrics.totalTokensUsed;
    }

    private void pruneHistory(JSONArray chatHistory) {
        int len = chatHistory.length();
        if (len <= 2) return;

        Set<String> seenTools = new HashSet<>();

        // Iterate backwards from second-newest to oldest to compact finished/superseded outputs
        for (int i = len - 2; i >= 0; i--) {
            try {
                JSONObject msg = chatHistory.getJSONObject(i);
                String role = msg.optString("role", "");
                String content = msg.optString("content", "");
                String toolName = msg.optString("name", "");

                if ("tool".equals(role) && content != null && !content.isEmpty()) {
                    boolean isWrite = !ToolExecutor.isReadOnlyTool(toolName);

                    if (isWrite && (content.contains("success") || content.contains("Applied") || content.contains("ok") || content.contains("Successfully"))) {
                        // Mark finished write action as COMPLETED to release token memory
                        msg.put("content", "[DONE & APPLIED] Task '" + toolName + "' executed successfully.");
                    } else if (seenTools.contains(toolName)) {
                        // Superseded read operation for the same tool -> release token memory
                        msg.put("content", "[DONE - Superseded] Tool '" + toolName + "' output already processed in a later step.");
                    } else {
                        seenTools.add(toolName);
                        // Compact older read tool outputs if older than the last 2 turns
                        if (i < len - 3) {
                            msg.put("content", compressToolResult(toolName, content));
                        }
                    }
                } else if ("assistant".equals(role) && content != null && content.length() > 600 && i < len - 2) {
                    msg.put("content", content.substring(0, 300) + "\n... [assistant reasoning compressed to save tokens] ...\n" + content.substring(Math.max(0, content.length() - 150)));
                }
            } catch (JSONException ignored) {}
        }
    }

    private String buildProjectStateSummary(JSONArray chatHistory) {
        ArrayList<String> recentFiles = new ArrayList<>();
        ArrayList<String> recentActions = new ArrayList<>();
        ArrayList<String> contextNotes = new ArrayList<>();

        for (int i = 0; i < chatHistory.length(); i++) {
            try {
                JSONObject msg = chatHistory.getJSONObject(i);
                String content = msg.optString("content", "");
                String role = msg.optString("role", "");
                String toolName = msg.optString("name", "");

                if ("tool".equals(role) && !toolName.isEmpty()) {
                    recentActions.add(toolName);
                }

                if (content != null && !content.trim().isEmpty()) {
                    Matcher fileMatcher = Pattern.compile("([A-Za-z0-9_./-]+\\.(?:java|kt|xml|gradle))").matcher(content);
                    while (fileMatcher.find()) {
                        String fileName = fileMatcher.group(1);
                        if (!recentFiles.contains(fileName)) {
                            recentFiles.add(fileName);
                        }
                    }

                    if (content.contains("AndroidManifest") || content.contains("uses-permission") || content.contains("application")) {
                        contextNotes.add("manifest");
                    }
                    if (content.contains("LinearLayout") || content.contains("RelativeLayout") || content.contains("layout") || content.contains("android:")) {
                        contextNotes.add("layout");
                    }
                    if (content.contains("onCreate") || content.contains("method") || content.contains("class")) {
                        contextNotes.add("code");
                    }
                }
            } catch (JSONException ignored) {}
        }

        StringBuilder summary = new StringBuilder();
        try {
            if (fragment != null && fragment.scId != null) {
                String xmlName = fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml";
                ProjectSnapshot snapshot = new ProjectSnapshot(fragment.scId, xmlName);
                summary.append(snapshot.toCompactSummaryString()).append("\n\n");
            }
        } catch (Exception ignored) {}

        summary.append("Recent tool actions: ").append(recentActions.isEmpty() ? "none" : joinLast(recentActions, 5));
        if (!recentFiles.isEmpty()) {
            summary.append("\nFiles recently referenced: ").append(joinLast(recentFiles, 5));
        }
        if (!contextNotes.isEmpty()) {
            summary.append("\nCurrent context: ").append(joinLast(contextNotes, 3));
        }
        return summary.toString();
    }

    private String compressToolResult(String toolName, String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }

        String raw = content.trim();
        if (raw.startsWith("[DONE")) {
            return raw;
        }

        final int maxChars = 400;
        if (raw.length() <= maxChars) {
            return raw;
        }

        String prefix = raw.substring(0, Math.min(220, raw.length()));
        String suffix = raw.substring(Math.max(0, raw.length() - 120));
        return "[DONE - Info Analyzed] Output for '" + toolName + "' compressed to save tokens:\n" + prefix + "\n... [middle section omitted] ...\n" + suffix;
    }

    private String joinLast(ArrayList<String> values, int maxCount) {
        if (values.isEmpty()) {
            return "none";
        }

        int start = Math.max(0, values.size() - maxCount);
        StringBuilder result = new StringBuilder();
        for (int i = start; i < values.size(); i++) {
            if (result.length() > 0) {
                result.append(", ");
            }
            result.append(values.get(i));
        }
        return result.toString();
    }

    private void handleToolCalls(JSONArray toolCalls, String thought, JSONArray chatHistory) {
        if (isCanceled) return;

        jC.projectOperationsExecutor.execute(() -> {
            try {
                // Prepare sanitized tool calls for history
                JSONArray sanitizedToolCalls = new JSONArray();
                for (int i = 0; i < toolCalls.length(); i++) {
                    JSONObject originalCall = toolCalls.getJSONObject(i);
                    JSONObject sanitizedCall = new JSONObject(originalCall.toString());
                    
                    if (sanitizedCall.has("function")) {
                        JSONObject function = sanitizedCall.getJSONObject("function");
                        String cleanFnName = AiClient.sanitizeToolName(function.optString("name", ""));
                        if (!cleanFnName.isEmpty()) {
                            function.put("name", cleanFnName);
                        }
                        // CRITICAL: Ensure 'arguments' is a STRING, even if the model sent an object
                        Object args = function.opt("arguments");
                        if (args != null && !(args instanceof String)) {
                            function.put("arguments", args.toString());
                        }
                    }
                    sanitizedToolCalls.put(sanitizedCall);
                }

                // Add the tool_calls message from assistant to history
                JSONObject assistantMsg = new JSONObject();
                assistantMsg.put("role", "assistant");
                assistantMsg.put("content", thought != null ? thought : JSONObject.NULL);
                assistantMsg.put("tool_calls", sanitizedToolCalls);
                chatHistory.put(assistantMsg);

                // Check for duplicate tool call loop
                if (toolCalls.length() == 1) {
                    try {
                        JSONObject call = toolCalls.getJSONObject(0);
                        JSONObject fn = call.optJSONObject("function");
                        if (fn != null) {
                            String tName = fn.optString("name", "");
                            String tArgs = fn.optString("arguments", "");
                            if (tName.equals(lastToolName) && tArgs.equals(lastToolArgs)) {
                                duplicateToolCallCount++;
                                if (duplicateToolCallCount >= MAX_DUPLICATE_TOOL_CALLS) {
                                    JSONObject toolResultMsg = new JSONObject();
                                    toolResultMsg.put("role", "tool");
                                    toolResultMsg.put("tool_call_id", call.optString("id", "call_loop_prevented"));
                                    toolResultMsg.put("name", tName);
                                    toolResultMsg.put("content", "Error: Duplicate tool call loop detected. You have executed this exact action " + duplicateToolCallCount + " times consecutively. Stop calling tools and reply to the user now.");
                                    chatHistory.put(toolResultMsg);

                                    mainHandler.post(() -> {
                                        fragment.setStatus(null);
                                        executeLoop(chatHistory);
                                    });
                                    return;
                                }
                            } else {
                                lastToolName = tName;
                                lastToolArgs = tArgs;
                                duplicateToolCallCount = 0;
                            }
                        }
                    } catch (Exception ignored) {}
                }

                // Use ToolExecutor for optimized parallel/sequential execution
                toolExecutor.executeBatch(toolCalls, new ToolExecutor.Callback() {
                    @Override
                    public void onToolStart(String toolName, JSONObject args) {
                        mainHandler.post(() -> {
                            fragment.onToolExecutionStarted(toolName, args);
                            HapticManager.vibrateToolCall();
                        });
                    }

                    @Override
                    public void onToolFinish(String toolName, boolean success, JSONObject args) {
                        mainHandler.post(() -> {
                            fragment.onToolExecutionFinished(toolName, success, args);
                        });
                    }

                    @Override
                    public void onComplete(List<ToolExecutor.ToolResult> results) {
                        if (isCanceled) return;

                        try {
                            boolean hasWriteTools = false;
                            for (ToolExecutor.ToolResult result : results) {
                                // Add to history
                                JSONObject toolResultMsg = new JSONObject();
                                toolResultMsg.put("role", "tool");
                                toolResultMsg.put("tool_call_id", result.toolCallId);
                                toolResultMsg.put("name", AiClient.sanitizeToolName(result.toolName));
                                toolResultMsg.put("content", result.content != null ? result.content : "");

                                // Track metrics
                                executionMetrics.toolsExecuted++;
                                if (result.fromCache) {
                                    executionMetrics.cacheHits++;
                                }

                                chatHistory.put(toolResultMsg);

                                // Check if tool is a write tool (not read-only)
                                if (!ToolExecutor.isReadOnlyTool(result.toolName)) {
                                    hasWriteTools = true;
                                }
                            }

                            // Refresh designer ONCE per batch if write tools were executed
                            if (hasWriteTools) {
                                mainHandler.post(() -> {
                                    fragment.refreshDesigner();
                                });
                            }

                            mainHandler.post(() -> {
                                fragment.setStatus("Thinking...");
                            });

                            mainHandler.postDelayed(() -> {
                                if (isCanceled) return;
                                executeLoop(chatHistory);
                            }, 800);

                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                fragment.setStatus(null);
                                fragment.addSystemMessage("Tool Result Error: " + e.getMessage());
                            });
                        }
                    }
                });

            } catch (Exception e) {
                mainHandler.post(() -> {
                    fragment.setStatus(null);
                    fragment.addSystemMessage("Tool Dispatch Error: " + e.getMessage());
                });
            }
        });
    }

    public String dispatchTool(String name, JSONObject args) throws Exception {
        switch (name) {
            case "get_device_info":
                return DeviceInfoAide.getDeviceInfo(context, args).toString();

            case "web_search":
                return WebSearchAide.searchWeb(args.getString("query")).toString();
                
            case "read_url":
            case "web_browse":
                return WebSearchAide.browseWebPage(args.getString("url")).toString();

            case "list_files":
            case "list_project_files":
                JSONObject fileList = new JSONObject();
                JSONArray files = new JSONArray();
                for (ProjectFileBean pf : jC.b(fragment.scId).b()) {
                    JSONObject file = new JSONObject();
                    file.put("java", pf.getJavaName());
                    file.put("xml", pf.getXmlName());
                    files.put(file);
                }
                fileList.put("files", files);
                return fileList.toString();

            case "find_files":
            case "search_project_files":
                String sQuery = args.getString("query").toLowerCase();
                JSONObject sResult = new JSONObject();
                JSONArray sFiles = new JSONArray();
                for (ProjectFileBean pf : jC.b(fragment.scId).b()) {
                    if (pf.getJavaName().toLowerCase().contains(sQuery) || pf.getXmlName().toLowerCase().contains(sQuery)) {
                        JSONObject file = new JSONObject();
                        file.put("java", pf.getJavaName());
                        file.put("xml", pf.getXmlName());
                        sFiles.put(file);
                    }
                }
                sResult.put("files", sFiles);
                return sResult.toString();

            case "read_layout_xml":
            case "get_layout_xml": {
                String fullXml;
                if (fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider) {
                    fullXml = ((SkAssistantDialog.CodeEditorProvider) fragment.getActivity()).getCodeText();
                } else {
                    fullXml = SketchwareXmlBridge.getRawXml(context, fragment.scId, fragment.projectFile);
                }
                String viewId = args.optString("viewId", args.optString("id", ""));
                String query = args.optString("query", "");
                int line = args.optInt("line", args.optInt("line_number", 0));
                int endLine = args.optInt("end_line", 0);
                return SketchwareXmlBridge.getLayoutSection(fullXml, viewId, query, line, endLine);
            }

            case "update_layout_xml":
            case "apply_layout_xml":
                return updateLayout(args);

            case "get_manifest_xml":
                String mSection = args.optString("section", "full");
                return SketchwareManifestBridge.getManifestSection(currentManifest(), mSection);

            case "add_manifest_component":
            case "add_component_tag":
                return SketchwareManifestAiHelper.addComponentTag(
                        context, fragment.scId,
                        args.optString("componentXml", args.optString("xml", "")),
                        args.optString("targetActivity", ""),
                        fragment.getActivity()
                ).toString();

            case "modify_application_attr":
            case "modify_application_attribute":
                return SketchwareManifestAiHelper.modifyApplicationAttribute(
                        context, fragment.scId,
                        args.getString("attrName"),
                        args.getString("attrValue"),
                        fragment.getActivity()
                ).toString();

            case "apply_direct_manifest":
                return SketchwareManifestAiHelper.applyDirectXmlEdit(
                        context, fragment.scId,
                        args.optString("newXml", args.optString("xml", "")),
                        fragment.getActivity()
                ).toString();

            case "find_manifest_entries":
            case "search_manifest": {
                int line = args.optInt("line", args.optInt("line_number", 0));
                int endLine = args.optInt("end_line", 0);
                if (line > 0) {
                    return SketchwareManifestBridge.getManifestLines(currentManifest(), line, endLine);
                }
                return SketchwareManifestBridge.searchManifest(currentManifest(), args.optString("query", ""));
            }

            case "add_java_imports":
            case "add_imports":
            case "inject_imports":
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                JSONArray pkgs = args.getJSONArray("packages");
                String targetJavaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "main");
                String[] pArray = new String[pkgs.length()];
                for(int i=0; i<pkgs.length(); i++) pArray[i] = pkgs.getString(i);
                boolean injected = AssistantImportInjector.injectImports(fragment.scId, targetJavaName, pArray, fragment.getActivity());
                if (injected) runOnMainSync(() -> fragment.refreshDesigner());
                return injected ? "Imports injected successfully." : "Imports already exist or injection failed.";

            case "read_source_blocks":
            case "edit_source_block":
            case "add_source_code":
            case "insert_source_code":
            case "add_source_directly":
            case "add_onCreate_code":
                String targetJava = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "main");
                String mbName = args.optString("moreBlockName", args.optString("moreBlock", ""));
                String evKey = args.optString("eventKey", args.optString("event", ""));
                if (evKey.isEmpty()) {
                    String targetId = args.optString("targetId", args.optString("componentId", args.optString("component", args.optString("viewId", ""))));
                    String eventName = args.optString("eventName", "");
                    if (!targetId.isEmpty() && !eventName.isEmpty()) {
                        evKey = targetId + "_" + eventName;
                    } else if (!targetId.isEmpty()) {
                        return "Error: Supply eventName with targetId.";
                    } else if (!eventName.isEmpty()) {
                        evKey = eventName;
                    }
                }
                if (!mbName.isEmpty()) {
                    String cleanMbName = mbName.startsWith("_") ? mbName.substring(1) : mbName;
                    evKey = cleanMbName.endsWith("_moreBlock") ? cleanMbName : (cleanMbName + "_moreBlock");
                }
                boolean read = "read_source_blocks".equals(name);
                String xmlNameForUndo = fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml";
                ProjectSnapshot previousBlocks = read ? null : new ProjectSnapshot(fragment.scId, xmlNameForUndo);
                try {
                    String result = AssistantImportInjector.sourceBlocks(fragment.scId, targetJava, evKey, name, args).toString();
                    if (!read) runOnMainSync(() -> {
                        fragment.undoSnapshot = previousBlocks;
                        fragment.setUndoVisible(true);
                        fragment.refreshDesigner();
                    });
                    return result;
                } catch (IllegalArgumentException | JSONException error) {
                    return "Error: " + error.getMessage();
                }

            case "list_methods":
            case "get_full_code":
            case "view_file_outline":
            case "get_class_outline":
            case "read_method":
            case "grep_code":
            case "search_in_code":
                String source;
                if (fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider) {
                    source = ((SkAssistantDialog.CodeEditorProvider) fragment.getActivity()).getCodeText();
                } else {
                    String javaName = args.optString("javaName", fragment.projectFile.getJavaName());
                    source = new yq(context, fragment.scId).getFileSrc(
                        javaName, 
                        jC.b(fragment.scId),
                        jC.a(fragment.scId),
                        jC.c(fragment.scId)
                    );
                }
                if ("list_methods".equals(name)) {
                    return SourceCodeAide.listMethods(source).toString();
                } else if ("view_file_outline".equals(name) || "get_class_outline".equals(name) || "get_full_code".equals(name)) {
                    if (source == null) return "Source not found.";
                    String[] lines = source.split("\n");
                    if (lines.length > 100 || "view_file_outline".equals(name) || "get_class_outline".equals(name)) {
                        return SourceCodeAide.getClassOutline(source).toString();
                    }
                    return source;
                } else if ("grep_code".equals(name) || "search_in_code".equals(name)) {
                    return SourceCodeAide.findSnippet(source, args.getString("query"), args.optInt("contextLines", 2)).toString();
                } else {
                    return SourceCodeAide.findMethod(source, args.getString("methodName")).toString();
                }

            case "modify_java_file":
            case "patch_java_file":
            case "modify_manifest_xml":
            case "patch_manifest_xml":
            case "add_java_patch":
            case "add_xml_patch":
                String ref = args.optString("reference", "");
                String input = args.optString("inputCode", "");
                String targetFileName = args.optString("xmlName", args.optString("javaName", ""));
                boolean isManifest = "modify_manifest_xml".equals(name) || "patch_manifest_xml".equals(name)
                        || "AndroidManifest.xml".equalsIgnoreCase(targetFileName)
                        || targetFileName.toLowerCase().endsWith("manifest.xml");

                if (isManifest) {
                    if (args.has("find") || args.has("replacement")) {
                        return manifestResult(SketchwareManifestAiHelper.replaceSnippet(context, fragment.scId,
                                args.getString("find"), args.getString("replacement"), fragment.getActivity()));
                    }
                    JSONObject manifestResult = SketchwareManifestAiHelper.applyXmlPatch(
                        context, fragment.scId, ref,
                        args.optInt("distance", 0),
                        args.optInt("front", args.optInt("after", 0)),
                        args.optInt("back", args.optInt("before", 0)),
                        args.optString("command", "insert"),
                        input,
                        fragment.getActivity()
                    );
                    return manifestResult(manifestResult);
                } else {
                    if (ref.isEmpty() || input.isEmpty()) return "Error: Supply reference and inputCode.";
                    String javaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "main");
                    String javaSrc;
                    if (fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider) {
                        javaSrc = ((SkAssistantDialog.CodeEditorProvider) fragment.getActivity()).getCodeText();
                    } else {
                        javaSrc = new yq(context, fragment.scId).getFileSrc(
                            javaName, 
                            jC.b(fragment.scId),
                            jC.a(fragment.scId),
                            jC.c(fragment.scId)
                        );
                    }
                    if (javaSrc != null && !javaSrc.contains(ref)) {
                        return "Error: Reference anchor line '" + ref + "' was not found in " + javaName + ". Please use grep_code or read_method to find the exact existing line before patching.";
                    }
                }

                if (fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider) {
                    SkAssistantDialog.CodeEditorProvider provider = (SkAssistantDialog.CodeEditorProvider) fragment.getActivity();
                    String inputCode = args.optString("inputCode", args.optString("command", ""));
                    if (inputCode.isEmpty()) {
                        inputCode = args.toString();
                    }
                    String currentCode = provider.getCodeText();
                    String finalCode;
                    if (!ref.isEmpty() && currentCode != null && currentCode.contains(ref)) {
                        finalCode = currentCode.replace(ref, inputCode);
                    } else {
                        finalCode = inputCode;
                    }
                    provider.setCodeText(finalCode);
                    return "Success: Code patched directly in editor for " + provider.getFileName();
                }
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                JSONObject patch = ("modify_java_file".equals(name) || "patch_java_file".equals(name) || "add_java_patch".equals(name)) ? SourceCodeAide.addJavaCommandToManager(
                    context, fragment.scId, args.getString("javaName"),
                    args.getString("reference"), args.optInt("distance", 0),
                    args.optInt("front", 0), args.optInt("back", 0),
                    args.getString("command"), args.getString("inputCode")
                ) : SourceCodeAide.addXmlCommandToManager(
                    context, fragment.scId, args.getString("xmlName"),
                    args.getString("reference"), args.optInt("distance", 0),
                    args.optInt("front", 0), args.optInt("back", 0),
                    args.getString("command"), args.getString("inputCode")
                );
                runOnMainSync(() -> fragment.refreshDesigner());
                return patch.toString();

            case "list_java_commands": {
                return SourceCodeAide.getJavaCommands(context, fragment.scId).toString();
            }

            case "edit_java_command": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                JSONObject res = SourceCodeAide.editJavaCommandInManager(
                        context, fragment.scId,
                        args.getInt("index"),
                        args.getString("javaName"),
                        args.getString("reference"),
                        args.optInt("distance", 0),
                        args.optInt("front", 0),
                        args.optInt("back", 0),
                        args.getString("command"),
                        args.getString("inputCode")
                );
                runOnMainSync(() -> fragment.refreshDesigner());
                return res.toString();
            }

            case "delete_java_command": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                JSONObject res = SourceCodeAide.deleteJavaCommandFromManager(context, fragment.scId, args.getInt("index"));
                runOnMainSync(() -> fragment.refreshDesigner());
                return res.toString();
            }

            case "clear_java_commands": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                JSONObject res = SourceCodeAide.clearJavaCommandsInManager(context, fragment.scId);
                runOnMainSync(() -> fragment.refreshDesigner());
                return res.toString();
            }

            case "toggle_local_library":
            case "manage_local_library":
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String libName = args.getString("libraryName");
                boolean libEnabled = args.getBoolean("enabled");
                if (libEnabled) fragment.librarySpecialist.applyLocalLibrary(libName);
                else fragment.librarySpecialist.disableLocalLibrary(libName);
                fragment.refreshDesigner();
                return "Request to " + (libEnabled ? "enable" : "disable") + " local library '" + libName + "' completed.";

            case "add_manifest_permission":
            case "add_permission":
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String perm = args.getString("permission");
                JSONObject permResult = SketchwareManifestAiHelper.addPermission(
                        context, fragment.scId, perm, fragment.getActivity()
                );
                runOnMainSync(() -> fragment.refreshDesigner());
                return permResult.toString();

            case "add_sketchware_component":
            case "add_component": {
                int typeId = args.optInt("type", -1);
                if (typeId == -1) {
                    typeId = args.optInt("componentType", -1);
                }
                if (typeId == -1) {
                    String typeStr = args.optString("componentType", args.optString("type", ""));
                    typeId = ComponentMatcher.resolveComponentType(typeStr);
                }
                if (!ComponentSpecialist.isValidComponentType(typeId)) {
                    String query = args.optString("componentType", args.optString("type", ""));
                    return "Error: Component type '" + query + "' does not exist. Use search_components to find valid component types.";
                }
                if (ComponentMatcher.isFirebaseComponent(typeId) && !ComponentMatcher.isFirebaseOn(fragment.scId)) {
                    return "Error: Cannot add Firebase component (" + ComponentBean.getComponentTypeName(typeId) + ") because Firebase library is disabled in project " + fragment.scId + ". Please enable Firebase under Library Settings first.";
                }
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String requestedId = args.optString("id", null);
                if (requestedId != null && requestedId.trim().isEmpty()) {
                    requestedId = null;
                }
                String compTargetJava = args.optString("javaName", null);
                int count = args.optInt("count", 1);
                
                final List<String> addedIds = new ArrayList<>();
                final String finalTargetJava = compTargetJava;
                final int finalTypeId = typeId;
                final String finalRequestedId = requestedId;
                runOnMainSync(() -> {
                    addedIds.addAll(fragment.componentSpecialist.applyBatchAddComponent(finalTargetJava, finalTypeId, finalRequestedId, count, null));
                    fragment.refreshDesigner();
                });
                
                String typeName = ComponentBean.getComponentTypeName(typeId);
                if (addedIds.isEmpty()) {
                    return "Failed to add component (" + typeName + ").";
                } else if (addedIds.size() == 1) {
                    return "Component '" + addedIds.get(0) + "' (" + typeName + ") added successfully.";
                } else {
                    return "Successfully added " + addedIds.size() + " " + typeName + " components in batch: " + addedIds.toString() + ".";
                }
            }

            case "remove_sketchware_component":
            case "remove_component":
            case "delete_component": {
                String componentId = args.optString("componentId", args.optString("id", null));
                if (componentId == null || componentId.trim().isEmpty()) {
                    return "Error: Component ID is required to remove a component.";
                }
                String remTargetJava = args.optString("javaName", null);
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                
                final boolean[] removed = new boolean[1];
                runOnMainSync(() -> {
                    removed[0] = fragment.componentSpecialist.applyRemoveComponent(remTargetJava, componentId);
                    fragment.refreshDesigner();
                });

                if (removed[0]) {
                    return "Component '" + componentId + "' removed successfully.";
                } else {
                    return "Error: Component '" + componentId + "' was not found in the activity.";
                }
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

            case "apply_custom_view":
                String cvName = args.getString("name");
                String cvXml = args.getString("xml");
                runOnMainSync(() -> {
                    fragment.layoutSpecialist.applyCustomView(cvName, cvXml);
                    fragment.refreshDesigner();
                });
                return "Applied custom view: " + cvName;

            case "get_project_structure": {
                String javaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "MainActivity.java");
                String category = args.optString("category", args.optString("section", "summary"));
                return ProjectStructureAide.getProjectStructureSummary(fragment.scId, javaName, category);
            }

            case "add_variables": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String javaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "MainActivity.java");
                JSONArray items = args.optJSONArray("items");
                final String[] res = new String[1];
                runOnMainSync(() -> {
                    res[0] = ProjectStructureAide.addVariables(getContext(), fragment.scId, javaName, items);
                    fragment.refreshDesigner();
                });
                return res[0];
            }

            case "add_lists": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String javaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "MainActivity.java");
                JSONArray items = args.optJSONArray("items");
                final String[] res = new String[1];
                runOnMainSync(() -> {
                    res[0] = ProjectStructureAide.addLists(getContext(), fragment.scId, javaName, items);
                    fragment.refreshDesigner();
                });
                return res[0];
            }

            case "add_more_block": {
                String rawMbName = args.optString("name", null);
                if (rawMbName == null || rawMbName.trim().isEmpty()) {
                    JSONObject errJson = new JSONObject();
                    try {
                        errJson.put("ok", false);
                        errJson.put("error", "Missing required argument 'name' for add_more_block.");
                    } catch (Exception ignored) {}
                    return errJson.toString();
                }
                final String finalMbName = rawMbName.startsWith("_") ? rawMbName.substring(1).trim() : rawMbName;

                String defaultJava = (fragment.projectFile != null) ? fragment.projectFile.getJavaName() : "MainActivity.java";
                String rawJavaName = args.optString("javaName", defaultJava);
                String resolvedJavaName = ProjectStructureAide.findActivityJavaName(fragment.scId, rawJavaName, defaultJava);

                if (resolvedJavaName == null) return "Error: Unknown activity " + rawJavaName;
                JSONArray params = args.has("params") ? args.getJSONArray("params") : null;
                String returnType = args.optString("returnType", null);
                String bodyJava = args.optString("body_java", null);
                boolean allowEmpty = args.optBoolean("allow_empty_on_body_error", false);
                return onMain(() -> {
                    String xmlName = fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml";
                    ProjectSnapshot previous = new ProjectSnapshot(fragment.scId, xmlName);
                    String result = ProjectStructureAide.addMoreBlock(context, fragment.scId, resolvedJavaName,
                            finalMbName, params, returnType, bodyJava, allowEmpty, fragment);
                    if (new JSONObject(result).optBoolean("ok")) {
                        fragment.undoSnapshot = previous;
                        fragment.setUndoVisible(true);
                        fragment.refreshDesigner();
                    }
                    return result;
                });
            }

            case "register_event": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String javaName = args.optString("javaName", fragment.projectFile != null ? fragment.projectFile.getJavaName() : "MainActivity.java");
                String targetKind = args.optString("targetKind", "");
                String targetId = args.optString("targetId", args.optString("componentId", ""));
                String eventName = args.getString("eventName");
                final String[] res = new String[1];
                runOnMainSync(() -> {
                    res[0] = ProjectStructureAide.registerEvent(getContext(), fragment.scId, javaName, targetKind, targetId, eventName);
                    fragment.refreshDesigner();
                });
                return res[0];
            }

            case "create_activity": {
                fragment.undoSnapshot = new ProjectSnapshot(fragment.scId, fragment.projectFile != null ? fragment.projectFile.getXmlName() : "main.xml");
                fragment.setUndoVisible(true);
                String actName = args.getString("name");
                JSONObject options = args.optJSONObject("options");
                int orientation = args.optInt("orientation", 0);
                int keyboardSetting = args.optInt("keyboard", 0);
                String layoutXml = args.optString("layout_xml", null);
                final String[] res = new String[1];
                runOnMainSync(() -> {
                    res[0] = ProjectStructureAide.createActivity(getContext(), fragment.scId, actName, options, orientation, keyboardSetting, layoutXml);
                    fragment.refreshDesigner();
                });
                return res[0];
            }

            case "run_project": {
                return ProjectRunnerAide.runProject(getContext(), fragment.scId);
            }

            case "search_chat_history":
            case "search_conversation":
            case "get_chat_history":
                return searchChatHistory(args);

            case "manage_resources": {
                String action = args.optString("action", "list").toLowerCase();
                String path = args.optString("path", "");
                switch (action) {
                    case "list":
                        return ResourceManagerAide.listResources(fragment.scId, path, args.optBoolean("recursive", true));
                    case "create_folder":
                        return ResourceManagerAide.createFolder(fragment.scId, path);
                    case "write_file":
                        return ResourceManagerAide.writeResourceFile(fragment.scId, path, args.optString("content", ""), args.optString("encoding", "text"));
                    case "read_file":
                        return ResourceManagerAide.readResourceFile(fragment.scId, path);
                    case "modify_file":
                        return ResourceManagerAide.modifyResourceFile(fragment.scId, path, args.optString("find", ""), args.optString("replacement", ""));
                    case "rename":
                        return ResourceManagerAide.renameResource(fragment.scId, path, args.optString("newName", ""));
                    case "delete":
                        return ResourceManagerAide.deleteResource(fragment.scId, path);
                    default:
                        return "Error: Unknown action '" + action + "' for manage_resources.";
                }
            }

            case "list_resources": {
                String path = args.optString("path", "");
                boolean recursive = args.optBoolean("recursive", true);
                return ResourceManagerAide.listResources(fragment.scId, path, recursive);
            }

            case "create_resource_folder": {
                String path = args.optString("path", "");
                return ResourceManagerAide.createFolder(fragment.scId, path);
            }

            case "write_resource_file": {
                String path = args.optString("path", "");
                String content = args.optString("content", "");
                String encoding = args.optString("encoding", "text");
                return ResourceManagerAide.writeResourceFile(fragment.scId, path, content, encoding);
            }

            case "read_resource_file": {
                String path = args.optString("path", "");
                return ResourceManagerAide.readResourceFile(fragment.scId, path);
            }

            case "modify_resource_file": {
                String path = args.optString("path", "");
                String find = args.optString("find", "");
                String replacement = args.optString("replacement", "");
                return ResourceManagerAide.modifyResourceFile(fragment.scId, path, find, replacement);
            }

            case "rename_resource": {
                String path = args.optString("path", "");
                String newName = args.optString("newName", "");
                return ResourceManagerAide.renameResource(fragment.scId, path, newName);
            }

            case "delete_resource": {
                String path = args.optString("path", "");
                return ResourceManagerAide.deleteResource(fragment.scId, path);
            }

            case "manage_java_files": {
                String action = args.optString("action", "list").toLowerCase();
                String path = args.optString("path", "");
                switch (action) {
                    case "list":
                        return JavaManagerAide.listJavaFiles(fragment.scId, path, args.optBoolean("recursive", true));
                    case "create_folder":
                        return JavaManagerAide.createJavaFolder(fragment.scId, path);
                    case "create_file":
                        return JavaManagerAide.createJavaFile(fragment.scId, path, args.optString("name", ""), args.optString("fileType", "class"), args.optString("content", null));
                    case "write_file":
                        return JavaManagerAide.writeJavaFile(fragment.scId, path, args.optString("content", ""));
                    case "read_file":
                        return JavaManagerAide.readJavaFile(fragment.scId, path);
                    case "modify_file":
                        return JavaManagerAide.modifyJavaFile(fragment.scId, path, args.optString("find", ""), args.optString("replacement", ""));
                    case "rename":
                        return JavaManagerAide.renameJavaFile(fragment.scId, path, args.optString("newName", ""), args.optBoolean("renameOccurrences", true));
                    case "delete":
                        return JavaManagerAide.deleteJavaFile(fragment.scId, path);
                    default:
                        return "Error: Unknown action '" + action + "' for manage_java_files.";
                }
            }

            case "list_java_files": {
                String path = args.optString("path", "");
                boolean recursive = args.optBoolean("recursive", true);
                return JavaManagerAide.listJavaFiles(fragment.scId, path, recursive);
            }

            case "create_java_folder": {
                String path = args.optString("path", "");
                return JavaManagerAide.createJavaFolder(fragment.scId, path);
            }

            case "create_java_file": {
                String fileName = args.optString("name", "");
                String folder = args.optString("path", "");
                String fileType = args.optString("fileType", "class");
                String content = args.optString("content", null);
                return JavaManagerAide.createJavaFile(fragment.scId, folder, fileName, fileType, content);
            }

            case "write_java_file": {
                String path = args.optString("path", "");
                String content = args.optString("content", "");
                return JavaManagerAide.writeJavaFile(fragment.scId, path, content);
            }

            case "read_java_file": {
                String path = args.optString("path", "");
                return JavaManagerAide.readJavaFile(fragment.scId, path);
            }

            case "modify_custom_java_file": {
                String path = args.optString("path", "");
                String find = args.optString("find", "");
                String replacement = args.optString("replacement", "");
                return JavaManagerAide.modifyJavaFile(fragment.scId, path, find, replacement);
            }

            case "rename_java_file": {
                String path = args.optString("path", "");
                String newName = args.optString("newName", "");
                boolean renameOccurrences = args.optBoolean("renameOccurrences", true);
                return JavaManagerAide.renameJavaFile(fragment.scId, path, newName, renameOccurrences);
            }

            case "delete_java_file": {
                String path = args.optString("path", "");
                return JavaManagerAide.deleteJavaFile(fragment.scId, path);
            }

            default:
                return "Error: Unknown tool '" + name + "'";
        }
    }

    private String currentManifest() throws Exception {
        return SketchwareManifestAiHelper.read(context, fragment.scId, fragment.getActivity());
    }

    private String manifestResult(JSONObject result) {
        return "success".equals(result.optString("status")) ? result.toString() : "Error: " + result.optString("message");
    }

    private String updateLayout(JSONObject args) throws Exception {
        boolean partial = args.has("find") || args.has("replacement");
        if (partial == args.has("xml")) return "Error: Supply either full xml or find and replacement.";
        String find = partial ? args.getString("find") : null;
        String replacement = partial ? args.getString("replacement") : null;
        String fullXml = partial ? null : args.getString("xml");
        return onMain(() -> {
            var editor = fragment.getActivity() instanceof SkAssistantDialog.CodeEditorProvider provider ? provider : null;
            if (editor != null && (editor.getFileName() == null || !editor.getFileName().endsWith(".xml")
                    || editor.getFileName().equalsIgnoreCase("AndroidManifest.xml"))) {
                return "Error: Open a layout XML file to use this tool.";
            }
            if (editor == null && fragment.projectFile == null) return "Error: No layout selected.";
            String current = partial ? (editor == null
                    ? SketchwareXmlBridge.getRawXml(context, fragment.scId, fragment.projectFile)
                    : editor.getCodeText()) : null;
            String xml;
            try {
                xml = partial ? LayoutXmlEdit.replaceOnce(current, find, replacement) : fullXml;
            } catch (IllegalArgumentException error) {
                return "Error: " + error.getMessage();
            }
            if (editor != null) {
                if (!XmlParsingHelper.validateXml(xml)) return "Error: Invalid XML. The editor was not changed.";
                editor.setCodeText(xml);
                return "Updated " + editor.getFileName();
            }
            String file = fragment.projectFile.getXmlName();
            ProjectSnapshot previous = new ProjectSnapshot(fragment.scId, file);
            var unchanged = partial ? LayoutXmlEdit.unchangedViews(current, xml) : null;
            SketchwareXmlBridge.applyAiXmlToSketchwareInternal(context, fragment.scId, file, xml, unchanged);
            fragment.undoSnapshot = previous;
            fragment.setUndoVisible(true);
            fragment.refreshDesigner();
            return "Updated " + file;
        });
    }

    private String searchChatHistory(JSONObject args) throws JSONException {
        if (fragment == null || fragment.messages == null) {
            JSONObject emptyRes = new JSONObject();
            emptyRes.put("total_messages", 0);
            emptyRes.put("matches_found", 0);
            emptyRes.put("results", new JSONArray());
            return emptyRes.toString();
        }

        String query = args.optString("query", "").trim().toLowerCase();
        String roleFilter = args.optString("role", "all").toLowerCase();
        int limit = Math.min(Math.max(1, args.optInt("limit", 15)), 50);
        int startIndex = args.optInt("startIndex", 0);

        List<SkAssistantFragment.Message> messageList;
        synchronized (fragment.messages) {
            messageList = new ArrayList<>(fragment.messages);
        }

        int totalMessages = messageList.size();
        if (startIndex < 0) {
            startIndex = Math.max(0, totalMessages + startIndex);
        } else if (startIndex >= totalMessages && totalMessages > 0) {
            startIndex = Math.max(0, totalMessages - limit);
        }

        JSONArray results = new JSONArray();

        for (int i = startIndex; i < totalMessages; i++) {
            if (results.length() >= limit) {
                break;
            }

            SkAssistantFragment.Message msg = messageList.get(i);
            if (msg == null || msg.role == null || msg.content == null) continue;

            String msgRole = msg.role.toLowerCase();

            // Filter status messages unless explicitly requested
            if ("status".equals(msgRole) && !"status".equals(roleFilter)) {
                continue;
            }

            // Role filtering
            if (!"all".equals(roleFilter) && !msgRole.equals(roleFilter)) {
                continue;
            }

            String content = msg.content;
            if (!query.isEmpty() && !content.toLowerCase().contains(query)) {
                continue;
            }

            JSONObject matchObj = new JSONObject();
            matchObj.put("index", i);
            matchObj.put("role", msg.role);

            // Truncate extremely long messages to prevent prompt token overflow
            if (content.length() > 2000) {
                matchObj.put("content", content.substring(0, 1000) + "\n... [content truncated, total length: " + content.length() + " chars] ...\n" + content.substring(content.length() - 500));
            } else {
                matchObj.put("content", content);
            }

            results.put(matchObj);
        }

        JSONObject resultObj = new JSONObject();
        resultObj.put("total_messages", totalMessages);
        resultObj.put("matches_found", results.length());
        resultObj.put("results", results);

        return resultObj.toString();
    }

    static <T> T onMain(java.util.concurrent.Callable<T> action) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return action.call();
        var task = new java.util.concurrent.FutureTask<>(action);
        if (!mainHandler.post(task)) throw new IllegalStateException("Editor is closing");
        try {
            return task.get();
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            task.cancel(false);
            Thread.currentThread().interrupt();
            throw e;
        }
    }

    private void runOnMainSync(Runnable runnable) throws Exception {
        onMain(() -> {
            runnable.run();
            return null;
        });
    }

    private String resolveUniqueComponentId(String scId, String javaName, String requestedId) {
        if (scId == null || javaName == null || requestedId == null) return requestedId;
        eC dataManager = jC.a(scId);
        if (dataManager == null) return requestedId;

        ArrayList<ComponentBean> existing = dataManager.e(javaName);
        if (existing == null || existing.isEmpty()) return requestedId;

        boolean exists = false;
        for (ComponentBean cb : existing) {
            if (cb != null && requestedId.equals(cb.componentId)) {
                exists = true;
                break;
            }
        }

        if (!exists) return requestedId;

        int counter = 2;
        String newId;
        while (true) {
            newId = requestedId + "_" + counter;
            boolean collision = false;
            for (ComponentBean cb : existing) {
                if (cb != null && newId.equals(cb.componentId)) {
                    collision = true;
                    break;
                }
            }
            if (!collision) {
                return newId;
            }
            counter++;
        }
    }

    // ========== EXECUTION METRICS INNER CLASS ==========
    
    /**
     * Tracks execution metrics for the current session.
     * Provides AI with awareness of performance and efficiency.
     */
    public static class ExecutionMetrics {
        public long sessionStartTime = System.currentTimeMillis();
        public int totalApiCalls = 0;
        public long totalTokensUsed = 0;
        public int toolsExecuted = 0;
        public int cacheHits = 0;
        
        public void recordApiCall(int promptTokens, int completionTokens, int totalTokens) {
            totalApiCalls++;
            totalTokensUsed += totalTokens;
        }
        
        public String summary() {
            long duration = System.currentTimeMillis() - sessionStartTime;
            double cacheHitRate = toolsExecuted > 0 ? (double) cacheHits / toolsExecuted * 100 : 0;
            return String.format(
                "Session Summary: %dms | API calls: %d | Tokens: %d | Tools: %d | Cache hits: %d (%.1f%%)",
                duration, totalApiCalls, totalTokensUsed, toolsExecuted, cacheHits, cacheHitRate
            );
        }
    }
}
