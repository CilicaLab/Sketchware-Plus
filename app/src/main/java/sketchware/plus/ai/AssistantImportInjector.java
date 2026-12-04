package sketchware.plus.ai;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;

import com.besome.sketch.beans.BlockBean;
import com.besome.sketch.beans.EventBean;
import com.besome.sketch.beans.ProjectFileBean;
import com.besome.sketch.editor.LogicEditorActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import a.a.a.eC;
import a.a.a.jC;
import a.a.a.wq;
import mod.hey.studios.moreblock.ReturnMoreblockManager;
import sketchware.plus.utility.SketchwareUtil;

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
        log(scId, "injectSourceDirectly ENTRY - scId: " + scId + ", javaName: " + javaName + ", eventKey: " + eventKey + ", code length: " + (code != null ? code.length() : 0));
        if (code == null || code.trim().isEmpty()) {
            log(scId, "injectSourceDirectly ABORTED - empty or null code");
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
            String targetEventKey = (eventKey != null && !eventKey.trim().isEmpty())
                    ? eventKey.trim() : "onCreate_initializeLogic";

            boolean isMbKey = targetEventKey.endsWith("_moreBlock");
            String requested = isMbKey ? targetEventKey.substring(0, targetEventKey.length() - "_moreBlock".length()) : targetEventKey;
            String cleanRequested = requested.startsWith("_") ? requested.substring(1) : requested;

            String key = null;
            var mbs = screenConfigHandler.i(javaName);
            if (mbs != null) {
                for (var mb : mbs) {
                    if (mb == null || mb.first == null) continue;
                    String mbNameClean = ReturnMoreblockManager.getMbName(mb.first);
                    if (requested.equals(mb.first) || requested.equals(mbNameClean)
                            || cleanRequested.equals(mb.first) || cleanRequested.equals(mbNameClean)) {
                        key = mb.first + "_moreBlock";
                        break;
                    }
                }
            }

            if (key != null) {
                targetEventKey = key;
            } else if (isMbKey) {
                log(scId, "injectSourceDirectly FAIL - More Block not found for key: " + targetEventKey);
                return false;
            } else {
                LogicIrBridge.ensureEventRegistered(screenConfigHandler, javaName, targetEventKey);
            }

            ArrayList<BlockBean> blocks = screenConfigHandler.a(javaName, targetEventKey);
            if (blocks == null) {
                blocks = new ArrayList<>();
            }

            // Check if an addSourceDirectly block already exists in this event to edit/update in-place
            BlockBean existingSourceBlock = null;
            for (BlockBean b : blocks) {
                if (b != null && "addSourceDirectly".equals(b.opCode)) {
                    existingSourceBlock = b;
                    break;
                }
            }

            if (existingSourceBlock != null) {
                if (existingSourceBlock.parameters == null) {
                    existingSourceBlock.parameters = new ArrayList<>();
                }
                if (existingSourceBlock.parameters.isEmpty()) {
                    existingSourceBlock.parameters.add(code);
                } else {
                    existingSourceBlock.parameters.set(0, code);
                }
                screenConfigHandler.a(javaName, targetEventKey, blocks);
                screenConfigHandler.k();
                log(scId, "injectSourceDirectly - Updated existing addSourceDirectly block in-place with new code.");
                return true;
            }

            int minSafeId = LogicIrBridge.getMinSafeBlockId(scId, javaName, targetEventKey);
            LogicIrBridge.sanitizeBlockIds(blocks, minSafeId);

            int maxId = 0;
            for (BlockBean b : blocks) {
                try {
                    int bId = Integer.parseInt(b.id);
                    if (bId > maxId) {
                        maxId = bId;
                    }
                } catch (NumberFormatException ignored) {}
            }
            int newId = Math.max(minSafeId, maxId + 1);

            BlockBean block = LogicIrBridge.sourceBlock(newId, code);

            if (!blocks.isEmpty()) {
                // The serialized list also contains expressions and nested stacks.
                var byId = new HashMap<String, BlockBean>();
                for (BlockBean item : blocks) byId.put(item.id, item);
                BlockBean tail = blocks.get(0);
                while (tail.nextBlock != -1) {
                    byId.remove(tail.id);
                    tail = byId.get(String.valueOf(tail.nextBlock));
                    if (tail == null) return false;
                }
                tail.nextBlock = newId;
            }

            blocks.add(block);
            screenConfigHandler.a(javaName, targetEventKey, blocks);
            screenConfigHandler.k();

            if (hostActivity != null) {
                hostActivity.runOnUiThread(() -> {
                    try {
                        //SketchwareUtil.toast("Assistant successfully added/updated code!");
                    } catch (Exception ignored) {}
                });
            }
            return true;
        }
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
