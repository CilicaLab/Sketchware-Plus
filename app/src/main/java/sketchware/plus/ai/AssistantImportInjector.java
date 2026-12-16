package sketchware.plus.ai;

import android.app.Activity;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.besome.sketch.beans.BlockBean;
import com.besome.sketch.beans.EventBean;
import com.besome.sketch.beans.ProjectFileBean;
import com.besome.sketch.editor.LogicEditorActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import a.a.a.eC;
import a.a.a.jC;
import mod.hey.studios.moreblock.ReturnMoreblockManager;

/**
 * A utility designed to assist the AI assistant in seamlessly injecting
 * imports directly into the user's active screen/activity data.
 */
public class AssistantImportInjector {

    public static void setLogPath(String path) {
    }

    public static void setScId(String scId) {
    }

    public static void log(String scId, String message) {
        android.util.Log.d("AssistantImportInjector", message);
    }

    public static void log(String message) {
        log(null, message);
    }

    /**
     * Injects one or more package imports into the specified project screen data.
     * Uses the same block structure, cleaning, and linking logic as the Component Manager (br.java).
     *
     * @param scId Project ID (sc_id). If null, attempts to resolve from hostActivity.
     * @param javaName Target activity Java name (e.g. "main" or "MainActivity.java"). If null, attempts to resolve from hostActivity.
     * @param importsToInject An array of import declarations or package strings (e.g., "java.util.List" or "import android.util.Log;").
     * @param hostActivity Optional host activity for showing UI feedback toast.
     * @return true if one or more imports were newly added; false if already existing or on failure.
     */
    public static boolean injectImports(String scId, String javaName, String[] importsToInject, Activity hostActivity) {
        log(scId, "injectImports ENTRY - scId: " + scId + ", javaName: " + javaName + ", imports count: " + (importsToInject != null ? importsToInject.length : 0));
        if (importsToInject == null || importsToInject.length == 0) {
            log(scId, "injectImports ABORTED - null or empty importsToInject");
            return false;
        }

        // Fallback scId and javaName resolution if not explicitly passed
        if (scId == null || scId.isEmpty() || javaName == null || javaName.isEmpty()) {
            if (hostActivity instanceof LogicEditorActivity) {
                LogicEditorActivity editor = (LogicEditorActivity) hostActivity;
                if (scId == null || scId.isEmpty()) {
                    scId = editor.getIntent().getStringExtra("sc_id");
                }
                if (javaName == null || javaName.isEmpty()) {
                    ProjectFileBean fileBean = editor.M;
                    if (fileBean != null) {
                        javaName = fileBean.getJavaName();
                    }
                }
            } else if (hostActivity != null) {
                Intent intent = hostActivity.getIntent();
                if (intent != null && (scId == null || scId.isEmpty())) {
                    scId = intent.getStringExtra("sc_id");
                }
            }
        }

        if (scId == null || scId.isEmpty() || javaName == null || javaName.isEmpty()) {
            return false;
        }

        String resolvedJava = ProjectStructureAide.findActivityJavaName(scId, javaName, javaName);
        if (resolvedJava != null && !resolvedJava.trim().isEmpty()) {
            javaName = resolvedJava;
        }

        eC screenConfigHandler = jC.a(scId);
        if (screenConfigHandler == null) {
            return false;
        }

        synchronized (screenConfigHandler) {
            EventBean importEvent = null;
            for (EventBean event : screenConfigHandler.g(javaName)) {
                if (event.eventType == EventBean.EVENT_TYPE_ACTIVITY && "Import".equals(event.eventName)) {
                    importEvent = event;
                    break;
                }
            }
            if (importEvent == null) {
                EventBean eventBean = new EventBean(EventBean.EVENT_TYPE_ACTIVITY, 0, "Import", "Import");
                screenConfigHandler.a(javaName, eventBean);
                importEvent = eventBean;
            }

            String eventKey = importEvent.getEventKey();
            ArrayList<BlockBean> blocks = screenConfigHandler.a(javaName, eventKey);
            if (blocks == null) {
                blocks = new ArrayList<>();
            }

            boolean updated = false;

            for (String singleImport : importsToInject) {
                if (singleImport == null || singleImport.trim().isEmpty()) {
                    continue;
                }

                // Clean the import line matching br.java / custom import logic
                String cleanedImport = singleImport.trim();
                if (cleanedImport.startsWith("import ")) {
                    cleanedImport = cleanedImport.substring(7);
                }
                if (cleanedImport.endsWith(";")) {
                    cleanedImport = cleanedImport.substring(0, cleanedImport.length() - 1);
                }
                cleanedImport = cleanedImport.trim();

                if (cleanedImport.isEmpty()) {
                    continue;
                }

                // Check for existing custom or create import blocks
                boolean exists = false;
                for (BlockBean b : blocks) {
                    if (("customImport".equals(b.opCode) || "customImport2".equals(b.opCode) || "createImport".equals(b.opCode))
                            && b.parameters != null && b.parameters.contains(cleanedImport)) {
                        exists = true;
                        break;
                    }
                }

                if (!exists) {
                    // Calculate next available ID to guarantee uniqueness
                    int maxId = 0;
                    for (BlockBean b : blocks) {
                        try {
                            int bId = Integer.parseInt(b.id);
                            if (bId > maxId) {
                                maxId = bId;
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                    int idCounter = maxId + 1;

                    BlockBean importBlock = new BlockBean(String.valueOf(idCounter), "import %s.import", " ", "", "customImport");
                    importBlock.parameters.add(cleanedImport);
                    importBlock.nextBlock = -1;
                    importBlock.subStack1 = -1;
                    importBlock.subStack2 = -1;

                    if (!blocks.isEmpty()) {
                        BlockBean lastBlock = blocks.get(blocks.size() - 1);
                        lastBlock.nextBlock = idCounter;
                    }

                    blocks.add(importBlock);
                    updated = true;
                }
            }

            if (updated) {
                screenConfigHandler.a(javaName, eventKey, blocks);
                screenConfigHandler.k();

                if (hostActivity != null) {
                    hostActivity.runOnUiThread(() -> {
                        try {
                            //SketchwareUtil.toast("Assistant successfully added required imports!");
                        } catch (Exception ignored) {}
                    });
                }
                return true;
            }
        }
        return false;
    }

    public static boolean injectImportsToCurrentActivity(Activity activeActivity, String[] importsToInject) {
        return injectImports(null, null, importsToInject, activeActivity);
    }

    public static boolean injectImports(String scId, String javaName, String[] importsToInject) {
        return injectImports(scId, javaName, importsToInject, null);
    }

    /**
     * Injects an 'Add source directly' block with custom code into the specified event or More Block (e.g. onCreate_initializeLogic or funcName_moreBlock).
     *
     * @param scId Project ID (sc_id). If null, attempts to resolve from hostActivity.
     * @param javaName Target activity Java name (e.g. "main" or "MainActivity.java"). If null, attempts to resolve from hostActivity.
     * @param eventKey Target event or More Block key (e.g. "onCreate_initializeLogic", or "funcName_moreBlock"). Defaults to "onCreate_initializeLogic".
     * @param code The Java code snippet to add via 'Add source directly'.
     * @param hostActivity Optional host activity for showing UI feedback toast and refreshing designer.
     * @return true if successfully added; false on failure.
     */
    public static boolean injectSourceDirectly(String scId, String javaName, String eventKey, String code, Activity hostActivity) {
        if (hostActivity instanceof LogicEditorActivity editor) {
            if (scId == null || scId.isEmpty()) scId = editor.getIntent().getStringExtra("sc_id");
            if ((javaName == null || javaName.isEmpty()) && editor.M != null) javaName = editor.M.getJavaName();
        } else if ((scId == null || scId.isEmpty()) && hostActivity != null) {
            scId = hostActivity.getIntent().getStringExtra("sc_id");
        }
        try {
            sourceBlocks(scId, javaName, eventKey, "add_source_code", new JSONObject().put("code", code));
            return true;
        } catch (Exception error) {
            log(scId, error.toString());
            return false;
        }
    }

    public static JSONObject sourceBlocks(String scId, String activity, String eventKey, String tool, JSONObject args)
            throws JSONException {
        String javaName = ProjectStructureAide.findActivityJavaName(scId, activity, null);
        if (javaName == null) throw new IllegalArgumentException("Unknown activity " + activity);
        eC manager = jC.a(scId);
        synchronized (manager) {
            String key = LogicIrBridge.normalizeEventKey(eventKey);
            boolean moreBlock = key.endsWith("_moreBlock");
            if (moreBlock) {
                String name = key.substring(0, key.length() - "_moreBlock".length());
                key = null;
                for (var mb : manager.i(javaName)) {
                    if (mb != null && mb.first != null && (name.equals(mb.first) || name.equals(ReturnMoreblockManager.getMbName(mb.first)))) {
                        key = mb.first + "_moreBlock";
                        break;
                    }
                }
                if (key == null) throw new IllegalArgumentException("Unknown More Block " + name);
            }

            ArrayList<BlockBean> blocks = manager.a(javaName, key);
            if (blocks == null) blocks = new ArrayList<>();
            JSONObject result = new JSONObject().put("javaName", javaName).put("eventKey", key);
            if ("read_source_blocks".equals(tool)) {
                String query = args.optString("query", args.optString("codeQuery", "")).trim();

                // If eventKey was omitted/empty but a search query was provided, search across ALL events/More Blocks in this activity
                if ((key == null || key.isEmpty()) && !query.isEmpty()) {
                    JSONArray matchingBlocks = new JSONArray();

                    // Search Activity Events
                    for (var eventBean : manager.g(javaName)) {
                        if (eventBean == null || eventBean.getEventKey() == null) continue;
                        String eKey = eventBean.getEventKey();
                        ArrayList<BlockBean> eBlocks = manager.a(javaName, eKey);
                        if (eBlocks != null) {
                            for (BlockBean b : eBlocks) {
                                if ("addSourceDirectly".equals(b.opCode)) {
                                    String code = sourceText(b);
                                    if (code.toLowerCase(Locale.US).contains(query.toLowerCase(Locale.US)) || b.id.equals(query)) {
                                        matchingBlocks.put(new JSONObject()
                                                .put("eventKey", eKey)
                                                .put("blockId", b.id)
                                                .put("code", code));
                                    }
                                }
                            }
                        }
                    }

                    // Search More Blocks
                    for (var mb : manager.i(javaName)) {
                        if (mb == null || mb.first == null) continue;
                        String mbKey = mb.first + "_moreBlock";
                        ArrayList<BlockBean> mbBlocks = manager.a(javaName, mbKey);
                        if (mbBlocks != null) {
                            for (BlockBean b : mbBlocks) {
                                if ("addSourceDirectly".equals(b.opCode)) {
                                    String code = sourceText(b);
                                    if (code.toLowerCase(Locale.US).contains(query.toLowerCase(Locale.US)) || b.id.equals(query)) {
                                        matchingBlocks.put(new JSONObject()
                                                .put("moreBlockName", mb.first)
                                                .put("eventKey", mbKey)
                                                .put("blockId", b.id)
                                                .put("code", code));
                                    }
                                }
                            }
                        }
                    }

                    return new JSONObject()
                            .put("javaName", javaName)
                            .put("query", query)
                            .put("blocks", matchingBlocks);
                }

                // Standard event / More Block read with optional query filter
                JSONArray sources = new JSONArray();
                for (BlockBean b : blocks) {
                    if ("addSourceDirectly".equals(b.opCode)) {
                        String code = sourceText(b);
                        if (query.isEmpty() || code.toLowerCase(Locale.US).contains(query.toLowerCase(Locale.US)) || b.id.equals(query)) {
                            sources.put(new JSONObject().put("blockId", b.id).put("code", code));
                        }
                    }
                }
                return result.put("blocks", sources);
            }

            if ("remove_source_block".equals(tool) || "delete_source_block".equals(tool)) {
                String id = args.optString("blockId", args.optString("id", "")).trim();
                String findSnippet = args.optString("find", args.optString("query", args.optString("code", ""))).trim();
                BlockBean target = null;
                for (BlockBean b : blocks) {
                    if (!"addSourceDirectly".equals(b.opCode)) continue;
                    if (!id.isEmpty() && id.equals(b.id)) {
                        target = b;
                        break;
                    }
                    if (id.isEmpty() && !findSnippet.isEmpty()) {
                        String st = sourceText(b);
                        if (st.equalsIgnoreCase(findSnippet) || st.contains(findSnippet)) {
                            target = b;
                            break;
                        }
                    }
                }
                if (target == null) {
                    throw new IllegalArgumentException("No matching source block found to remove in event/moreBlock '" + (key != null ? key : "all") + "'.");
                }
                int targetIntId = -1;
                try {
                    targetIntId = Integer.parseInt(target.id);
                } catch (Exception ignored) {}
                int nextIntId = target.nextBlock;

                if (targetIntId != -1) {
                    for (BlockBean b : blocks) {
                        if (b != null && b.nextBlock == targetIntId) {
                            b.nextBlock = nextIntId;
                        }
                    }
                }
                blocks.remove(target);
                result.put("removedBlockId", target.id);
                result.put("removedCode", sourceText(target));
                result.put("success", true);
            } else if ("edit_source_block".equals(tool)) {
                String id = args.getString("blockId");
                BlockBean target = null;
                for (BlockBean b : blocks) {
                    if (id.equals(b.id)) {
                        if (target != null) throw new IllegalArgumentException("Duplicate block ID " + id);
                        target = b;
                    }
                }
                if (target == null || !"addSourceDirectly".equals(target.opCode)) {
                    throw new IllegalArgumentException("Read the source blocks in this event to select a current block ID.");
                }
                String current = sourceText(target);
                String find = args.getString("find");
                String replacement = args.getString("replacement");
                String changed = current.isEmpty() && find.isEmpty() ? replacement : ExactTextEdit.replace(current, find, replacement);
                if (target.parameters == null) target.parameters = new ArrayList<>();
                if (target.parameters.isEmpty()) target.parameters.add(changed);
                else target.parameters.set(0, changed);
                result.put("blockId", id);
            } else {
                String code = args.getString("code");
                if (code.trim().isEmpty()) throw new IllegalArgumentException("Supply Java code to append.");
                int newId = LogicIrBridge.getMinSafeBlockId(scId, javaName, key);
                Map<Integer, BlockBean> byId = new HashMap<>();
                for (BlockBean b : blocks) {
                    int id = Integer.parseInt(b.id);
                    if (byId.put(id, b) != null) throw new IllegalArgumentException("Duplicate block ID " + id);
                    newId = Math.max(newId, Math.addExact(id, 1));
                }
                BlockBean tail = blocks.isEmpty() ? null : blocks.get(0);
                while (tail != null && tail.nextBlock != -1) {
                    byId.remove(Integer.parseInt(tail.id));
                    tail = byId.get(tail.nextBlock);
                    if (tail == null) throw new IllegalArgumentException("Invalid next-block chain in " + key);
                }
                BlockBean added = LogicIrBridge.sourceBlock(newId, code);
                final String addedEventKey = key;
                if (!moreBlock && !"onCreate_initializeLogic".equals(key)
                        && manager.g(javaName).stream().noneMatch(e -> e != null && addedEventKey.equals(e.getEventKey()))
                        && !LogicIrBridge.ensureEventRegistered(manager, javaName, key)) {
                    throw new IllegalArgumentException("Could not register event " + key);
                }
                if (tail != null) tail.nextBlock = newId;
                blocks.add(added);
                result.put("blockId", added.id);
            }
            manager.a(javaName, key, blocks);
            manager.k();
            return result;
        }
    }

    private static String sourceText(BlockBean block) {
        return block.parameters == null || block.parameters.isEmpty() ? "" : block.parameters.get(0);
    }

    /**
     * Injects an 'Add source directly' block with custom code into the onCreate (initializeLogic) event of the specified project screen data.
     *
     * @param scId Project ID (sc_id). If null, attempts to resolve from hostActivity.
     * @param javaName Target activity Java name (e.g. "main" or "MainActivity.java"). If null, attempts to resolve from hostActivity.
     * @param code The Java code snippet to add via 'Add source directly'.
     * @param hostActivity Optional host activity for showing UI feedback toast and refreshing designer.
     * @return true if successfully added; false on failure.
     */
    public static boolean injectOnCreateSource(String scId, String javaName, String code, Activity hostActivity) {
        return injectSourceDirectly(scId, javaName, "onCreate_initializeLogic", code, hostActivity);
    }

    public static boolean injectOnCreateSource(String scId, String javaName, String code) {
        return injectOnCreateSource(scId, javaName, code, null);
    }
}
