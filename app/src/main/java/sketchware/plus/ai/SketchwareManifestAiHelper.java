package sketchware.plus.ai;

import android.app.Activity;
import android.content.Context;

import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import a.a.a.eC;
import mod.hey.studios.code.SrcCodeEditor;
import a.a.a.jC;
import a.a.a.jq;
import a.a.a.yq;
import mod.hey.studios.util.Helper;
import sketchware.plus.utility.FilePathUtil;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.GsonUtils;
import sketchware.plus.xml.ManifestEdits;
import sketchware.plus.xml.ManifestMerge;

/**
 * AI Helper for AndroidManifest.xml inspection, component injection, attribute modification,
 * and direct XML editing with validation and editor UI synchronization.
 */
public class SketchwareManifestAiHelper {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    /**
     * Retrieves the current merged AndroidManifest.xml for the given project.
     */
    public static String read(Context context, String scId, Activity activity) throws Exception {
        if (activity instanceof SrcCodeEditor editor && editor.isProjectManifest(scId)) {
            return ToolOrchestrator.onMain(editor::getCodeText);
        }
        String generated = new yq(context, scId).getGeneratedManifest();
        return ManifestEdits.apply(ManifestEdits.read(scId), generated);
    }

    private interface Edit {
        String apply(String current) throws Exception;
    }

    private static JSONObject update(Context context, String scId, Activity activity, Edit edit) {
        JSONObject result = new JSONObject();
        try {
            if (activity instanceof SrcCodeEditor editor && editor.isProjectManifest(scId)) {
                String current = ToolOrchestrator.onMain(editor::getCodeText);
                String updated = edit.apply(current);
                ToolOrchestrator.onMain(() -> {
                    if (!current.equals(editor.getCodeText())) throw new IllegalStateException("Manifest changed during the edit. Read it again.");
                    editor.saveProjectManifestText(updated);
                    return null;
                });
            } else {
                String snapshot = ManifestEdits.read(scId);
                String generated = new yq(context, scId).getGeneratedManifest();
                String current = ManifestEdits.apply(snapshot, generated);
                String updated = edit.apply(current);
                if (!current.equals(updated)) ManifestEdits.save(scId, snapshot, generated, updated);
            }
            result.put("status", "success");
            result.put("message", "AndroidManifest.xml updated.");
        } catch (Exception error) {
            try {
                result.put("status", "error");
                result.put("message", error.toString());
            } catch (org.json.JSONException ignored) {}
        }
        return result;
    }

    public static JSONObject applyDirectXmlEdit(Context context, String scId, String xml, Activity activity) {
        return update(context, scId, activity, current -> xml);
    }

    static JSONObject replaceSnippet(Context context, String scId, String find, String replacement, Activity activity) {
        return update(context, scId, activity, current -> ExactTextEdit.replace(current, find, replacement));
    }

    /**
     * Injects a component XML tag (service, receiver, provider, meta-data, intent-filter) into <application>
     * or into a target <activity>.
     */
    public static JSONObject addComponentTag(Context context, String scId, String componentXml, String targetActivity, Activity activity) {
        return update(context, scId, activity, current -> {
            Document doc = parseXmlDocument(current);
            Element root = doc.getDocumentElement();
            Element app = (Element) root.getElementsByTagName("application").item(0);
            Element target = app;
            if (targetActivity != null && !targetActivity.trim().isEmpty()) {
                String requested = targetActivity.trim();
                String pkg = root.getAttribute("package");
                target = null;
                NodeList activities = app.getElementsByTagName("activity");
                for (int i = 0; i < activities.getLength(); i++) {
                    Element candidate = (Element) activities.item(i);
                    String name = candidate.getAttributeNS(ANDROID_NS, "name");
                    if (!name.isEmpty() && className(pkg, name).equals(className(pkg, requested))) {
                        target = candidate;
                        break;
                    }
                }
                if (target == null) throw new IllegalArgumentException("Unknown activity " + requested);
            }
            Document snippet = parseXmlDocument("<wrapper xmlns:android=\"" + ANDROID_NS + "\">" + componentXml + "</wrapper>");
            NodeList children = snippet.getDocumentElement().getChildNodes();
            boolean inserted = false;
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof Element child) {
                    target.appendChild(doc.importNode(child, true));
                    inserted = true;
                }
            }
            if (!inserted) throw new IllegalArgumentException("Supply an XML element to add.");
            return formatDocument(doc);
        });
    }

    private static String className(String pkg, String name) {
        if (name.startsWith(".")) return pkg + name;
        return name.contains(".") ? name : pkg + "." + name;
    }

    /**
     * Adds or modifies an attribute on the <application> tag.
     */
    public static JSONObject modifyApplicationAttribute(Context context, String scId, String attrName, String attrValue, Activity activity) {
        return update(context, scId, activity, current -> {
            Document doc = parseXmlDocument(current);
            Element application = (Element) doc.getDocumentElement().getElementsByTagName("application").item(0);
            String name = attrName.startsWith("android:") ? attrName.substring(8) : attrName;
            application.setAttributeNS(ANDROID_NS, "android:" + name, attrValue);
            return formatDocument(doc);
        });
    }

    /**
     * Adds a permission to the project and ensures <uses-permission> is present in the manifest.
     */
    public static JSONObject addPermission(Context context, String scId, String permission, Activity activity) {
        JSONObject result = new JSONObject();
        try {
            if (permission == null || permission.trim().isEmpty()) {
                result.put("status", "error");
                result.put("message", "Permission name cannot be empty.");
                return result;
            }

            String cleanPerm = permission.trim();
            if (!cleanPerm.startsWith("android.permission.") && !cleanPerm.contains(".")) {
                cleanPerm = "android.permission." + cleanPerm;
            }

            // 1. Add to Sketchware bitmask permission manager if matched
            eC dataManager = jC.a(scId);
            int permMask = 0;
            if (cleanPerm.equals("android.permission.CALL_PHONE")) permMask = jq.PERMISSION_CALL_PHONE;
            else if (cleanPerm.equals("android.permission.INTERNET")) permMask = jq.PERMISSION_INTERNET;
            else if (cleanPerm.equals("android.permission.VIBRATE")) permMask = jq.PERMISSION_VIBRATE;
            else if (cleanPerm.equals("android.permission.ACCESS_NETWORK_STATE")) permMask = jq.PERMISSION_ACCESS_NETWORK_STATE;
            else if (cleanPerm.equals("android.permission.CAMERA")) permMask = jq.PERMISSION_CAMERA;
            else if (cleanPerm.equals("android.permission.READ_EXTERNAL_STORAGE")) permMask = jq.PERMISSION_READ_EXTERNAL_STORAGE;
            else if (cleanPerm.equals("android.permission.WRITE_EXTERNAL_STORAGE")) permMask = jq.PERMISSION_WRITE_EXTERNAL_STORAGE;
            else if (cleanPerm.equals("android.permission.RECORD_AUDIO")) permMask = jq.PERMISSION_RECORD_AUDIO;
            else if (cleanPerm.equals("android.permission.BLUETOOTH")) permMask = jq.PERMISSION_BLUETOOTH;
            else if (cleanPerm.equals("android.permission.BLUETOOTH_ADMIN")) permMask = jq.PERMISSION_BLUETOOTH_ADMIN;
            else if (cleanPerm.equals("android.permission.ACCESS_FINE_LOCATION")) permMask = jq.PERMISSION_ACCESS_FINE_LOCATION;

            if (permMask != 0) {
                dataManager.l.addPermission(permMask);
            }

            // 2. Save to permission.json
            try {
                FilePathUtil pathUtil = new FilePathUtil();
                String permissionFilePath = pathUtil.getPathPermission(scId);
                ArrayList<String> permList = new ArrayList<>();
                if (FileUtil.isExistFile(permissionFilePath)) {
                    String existingContent = FileUtil.readFile(permissionFilePath);
                    if (!existingContent.trim().isEmpty()) {
                        permList = GsonUtils.getGson().fromJson(existingContent, Helper.TYPE_STRING);
                    }
                }
                if (permList == null) permList = new ArrayList<>();
                if (!permList.contains(cleanPerm)) {
                    permList.add(cleanPerm);
                    FileUtil.writeFile(permissionFilePath, GsonUtils.getGson().toJson(permList));
                }
            } catch (Exception ex) {
                throw new IllegalStateException("Could not update project permissions.", ex);
            }

            // 3. Ensure <uses-permission> tag exists in current manifest DOM
            String permissionName = cleanPerm;
            return update(context, scId, activity, current -> {
                Document doc = parseXmlDocument(current);
                Element root = doc.getDocumentElement();
                NodeList permissions = root.getElementsByTagName("uses-permission");
                for (int i = 0; i < permissions.getLength(); i++) {
                    Element existing = (Element) permissions.item(i);
                    if (permissionName.equals(existing.getAttributeNS(ANDROID_NS, "name"))) return current;
                }
                Element added = doc.createElement("uses-permission");
                added.setAttributeNS(ANDROID_NS, "android:name", permissionName);
                root.insertBefore(added, root.getElementsByTagName("application").item(0));
                return formatDocument(doc);
            });
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Failed to add permission: " + e.getMessage(), e);
            try {
                result.put("status", "error");
                result.put("message", "Failed to add permission: " + e.getMessage());
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    /**
     * Applies an XML patch relative to a reference anchor line in AndroidManifest.xml.
     */
    public static JSONObject applyXmlPatch(Context context, String scId, String reference, int distance, int after, int before, String command, String inputCode, Activity activity) {
        return update(context, scId, activity, current -> {
            if (reference == null || reference.trim().isEmpty()) throw new IllegalArgumentException("Supply a reference anchor.");
            String cmd = command == null ? "insert" : command.trim().toLowerCase(java.util.Locale.ROOT);
            if (cmd.startsWith("find-replace")) {
                if (!current.contains(reference)) throw new IllegalArgumentException("Reference not found.");
                if ("find-replace-all".equals(cmd)) return current.replace(reference, inputCode);
                if ("find-replace-first".equals(cmd)) {
                    int at = current.indexOf(reference);
                    return current.substring(0, at) + inputCode + current.substring(at + reference.length());
                }
                if ("find-replace".equals(cmd)) return ExactTextEdit.replace(current, reference, inputCode);
            }
            int at = ExactTextEdit.locate(current, reference);
            String newline = current.contains("\r\n") ? "\r\n" : "\n";
            String[] lines = current.split(newline, -1);
            int line = current.substring(0, at).split("\n", -1).length - 1;
            long target = (long) line + (after > 0 ? Math.max(after, distance) : before > 0 ? -before : distance);
            if (target < 0 || target >= lines.length) throw new IllegalArgumentException("Offset is outside the manifest.");
            int index = (int) target;
            switch (cmd) {
                case "replace" -> lines[index] = inputCode;
                case "insert_before" -> lines[index] = inputCode + newline + lines[index];
                case "insert", "add", "insert_after" -> lines[index] = before > 0
                        ? inputCode + newline + lines[index] : lines[index] + newline + inputCode;
                default -> throw new IllegalArgumentException("Unsupported manifest command " + command);
            }
            return String.join(newline, lines);
        });
    }

    private static Document parseXmlDocument(String xml) throws Exception {
        if (xml.contains("<!DOCTYPE")) throw new IllegalArgumentException("Document types are unsupported.");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private static String formatDocument(Document doc) throws Exception {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(doc), new StreamResult(writer));
        return writer.toString();
    }
}
