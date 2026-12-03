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
import a.a.a.hC;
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
    public static String getLiveManifest(Context context, String scId) {
        try {
            eC dataManager = jC.a(scId);
            hC fileManager = jC.b(scId);
            yq workspace = new yq(context, scId);
            String manifest = workspace.getFileSrc("AndroidManifest.xml", fileManager, dataManager, jC.c(scId));
            if (manifest != null && !manifest.trim().isEmpty()) {
                return manifest;
            }
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Error generating live manifest: " + e.getMessage(), e);
        }
        return "<!-- Failed to generate manifest -->";
    }

    /**
     * Validates, saves, and applies direct XML modifications to AndroidManifest.xml.
     */
    public static JSONObject applyDirectXmlEdit(Context context, String scId, String newXml, Activity activity) {
        JSONObject result = new JSONObject();
        try {
            if (newXml == null || newXml.trim().isEmpty()) {
                result.put("status", "error");
                result.put("message", "Manifest XML cannot be empty.");
                return result;
            }

            // 1. Validate XML structure
            ManifestMerge.validate(newXml);

            // 2. Read snapshot & baseline
            String currentSnapshot = ManifestEdits.read(scId);
            String generated = new yq(context, scId).getGeneratedManifest();
            String baseline = generated;
            if (currentSnapshot != null) {
                try {
                    ManifestEdits decoded = ManifestEdits.decode(currentSnapshot);
                    baseline = decoded.baseline;
                } catch (Exception ignored) {
                }
            }

            // 3. Save snapshot pair
            ManifestEdits.save(scId, currentSnapshot, baseline, newXml);

            // 4. Update yq workspace
            new yq(context, scId).a("AndroidManifest.xml", newXml);

            // 5. Synchronize active UI CodeEditor if open
            if (activity instanceof SkAssistantDialog.CodeEditorProvider provider) {
                String title = provider.getFileName();
                if (title != null && (title.contains("Manifest") || title.endsWith(".xml"))) {
                    activity.runOnUiThread(() -> provider.setCodeText(newXml));
                }
            }

            result.put("status", "success");
            result.put("message", "AndroidManifest.xml updated and merged successfully.");
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Failed to apply direct XML edit: " + e.getMessage(), e);
            try {
                result.put("status", "error");
                result.put("message", "XML Validation Error: " + e.getMessage());
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    /**
     * Injects a component XML tag (service, receiver, provider, meta-data, intent-filter) into <application>
     * or into a target <activity>.
     */
    public static JSONObject addComponentTag(Context context, String scId, String componentXml, String targetActivity, Activity activity) {
        JSONObject result = new JSONObject();
        try {
            String currentManifest = getLiveManifest(context, scId);
            Document doc = parseXmlDocument(currentManifest);
            Element root = doc.getDocumentElement();

            NodeList appList = root.getElementsByTagName("application");
            if (appList.getLength() == 0) {
                result.put("status", "error");
                result.put("message", "<application> tag not found in manifest.");
                return result;
            }
            Element appElement = (Element) appList.item(0);

            Document snippetDoc = parseXmlSnippet("<wrapper>" + componentXml + "</wrapper>");
            Element snippetRoot = snippetDoc.getDocumentElement();
            NodeList children = snippetRoot.getChildNodes();

            Element parentTarget = appElement;
            if (targetActivity != null && !targetActivity.trim().isEmpty()) {
                String targetName = targetActivity.trim();
                NodeList actList = appElement.getElementsByTagName("activity");
                for (int i = 0; i < actList.getLength(); i++) {
                    Element act = (Element) actList.item(i);
                    String name = act.getAttribute("android:name");
                    if (name.equals(targetName) || name.endsWith("." + targetName) || targetName.endsWith(name)) {
                        parentTarget = act;
                        break;
                    }
                }
            }

            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node.getNodeType() == Node.ELEMENT_NODE) {
                    Node imported = doc.importNode(node, true);
                    parentTarget.appendChild(imported);
                }
            }

            String updatedXml = formatDocument(doc);
            return applyDirectXmlEdit(context, scId, updatedXml, activity);
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Failed to add component tag: " + e.getMessage(), e);
            try {
                result.put("status", "error");
                result.put("message", "Failed to insert component: " + e.getMessage());
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    /**
     * Adds or modifies an attribute on the <application> tag.
     */
    public static JSONObject modifyApplicationAttribute(Context context, String scId, String attrName, String attrValue, Activity activity) {
        JSONObject result = new JSONObject();
        try {
            String currentManifest = getLiveManifest(context, scId);
            Document doc = parseXmlDocument(currentManifest);
            NodeList appList = doc.getElementsByTagName("application");
            if (appList.getLength() == 0) {
                result.put("status", "error");
                result.put("message", "<application> tag not found in manifest.");
                return result;
            }
            Element appElement = (Element) appList.item(0);

            String cleanAttrName = attrName.startsWith("android:") ? attrName.substring(8) : attrName;
            appElement.setAttributeNS(ANDROID_NS, "android:" + cleanAttrName, attrValue);

            String updatedXml = formatDocument(doc);
            return applyDirectXmlEdit(context, scId, updatedXml, activity);
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Failed to modify application attribute: " + e.getMessage(), e);
            try {
                result.put("status", "error");
                result.put("message", "Failed to modify attribute: " + e.getMessage());
            } catch (Exception ignored) {
            }
        }
        return result;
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
            if (cleanPerm.contains("CALL_PHONE")) permMask = jq.PERMISSION_CALL_PHONE;
            else if (cleanPerm.contains("INTERNET")) permMask = jq.PERMISSION_INTERNET;
            else if (cleanPerm.contains("VIBRATE")) permMask = jq.PERMISSION_VIBRATE;
            else if (cleanPerm.contains("ACCESS_NETWORK_STATE")) permMask = jq.PERMISSION_ACCESS_NETWORK_STATE;
            else if (cleanPerm.contains("CAMERA")) permMask = jq.PERMISSION_CAMERA;
            else if (cleanPerm.contains("READ_EXTERNAL_STORAGE")) permMask = jq.PERMISSION_READ_EXTERNAL_STORAGE;
            else if (cleanPerm.contains("WRITE_EXTERNAL_STORAGE")) permMask = jq.PERMISSION_WRITE_EXTERNAL_STORAGE;
            else if (cleanPerm.contains("RECORD_AUDIO")) permMask = jq.PERMISSION_RECORD_AUDIO;
            else if (cleanPerm.contains("BLUETOOTH")) permMask = jq.PERMISSION_BLUETOOTH;
            else if (cleanPerm.contains("BLUETOOTH_ADMIN")) permMask = jq.PERMISSION_BLUETOOTH_ADMIN;
            else if (cleanPerm.contains("ACCESS_FINE_LOCATION")) permMask = jq.PERMISSION_ACCESS_FINE_LOCATION;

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
                android.util.Log.e("ManifestAiHelper", "Error updating permission JSON: " + ex.getMessage());
            }

            // 3. Ensure <uses-permission> tag exists in current manifest DOM
            String currentManifest = getLiveManifest(context, scId);
            Document doc = parseXmlDocument(currentManifest);
            Element root = doc.getDocumentElement();

            boolean exists = false;
            NodeList permNodes = root.getElementsByTagName("uses-permission");
            for (int i = 0; i < permNodes.getLength(); i++) {
                Element p = (Element) permNodes.item(i);
                if (cleanPerm.equals(p.getAttribute("android:name")) || cleanPerm.equals(p.getAttributeNS(ANDROID_NS, "name"))) {
                    exists = true;
                    break;
                }
            }

            if (!exists) {
                Element newPerm = doc.createElement("uses-permission");
                newPerm.setAttributeNS(ANDROID_NS, "android:name", cleanPerm);
                Node appNode = root.getElementsByTagName("application").item(0);
                if (appNode != null) {
                    root.insertBefore(newPerm, appNode);
                } else {
                    root.appendChild(newPerm);
                }
                String updatedXml = formatDocument(doc);
                return applyDirectXmlEdit(context, scId, updatedXml, activity);
            } else {
                result.put("status", "success");
                result.put("message", "Permission '" + cleanPerm + "' is already present in AndroidManifest.xml.");
                return result;
            }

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
        JSONObject result = new JSONObject();
        try {
            String currentManifest = getLiveManifest(context, scId);
            if (currentManifest == null || currentManifest.trim().isEmpty()) {
                result.put("status", "error");
                result.put("message", "Manifest is empty.");
                return result;
            }

            String[] lines = currentManifest.split("\n");
            int targetIndex = -1;
            String refLower = reference.toLowerCase().trim();

            for (int i = 0; i < lines.length; i++) {
                if (lines[i].toLowerCase().contains(refLower)) {
                    targetIndex = i;
                    break;
                }
            }

            if (targetIndex == -1) {
                result.put("status", "error");
                result.put("message", "Reference anchor '" + reference + "' not found in AndroidManifest.xml.");
                return result;
            }

            int insertAt = targetIndex;
            if (after > 0 || distance > 0) {
                insertAt = Math.min(lines.length, targetIndex + Math.max(after, distance));
            } else if (before > 0) {
                insertAt = Math.max(0, targetIndex - before);
            }

            StringBuilder sb = new StringBuilder();
            String cmd = command != null ? command.toLowerCase().trim() : "insert";

            for (int i = 0; i < lines.length; i++) {
                if (i == insertAt) {
                    if ("replace".equals(cmd)) {
                        sb.append(inputCode).append("\n");
                        continue;
                    } else if ("insert_before".equals(cmd) || before > 0) {
                        sb.append(inputCode).append("\n").append(lines[i]).append("\n");
                        continue;
                    } else {
                        sb.append(lines[i]).append("\n").append(inputCode).append("\n");
                        continue;
                    }
                }
                sb.append(lines[i]).append("\n");
            }

            String patchedXml = sb.toString();
            return applyDirectXmlEdit(context, scId, patchedXml, activity);
        } catch (Exception e) {
            android.util.Log.e("ManifestAiHelper", "Failed to patch manifest XML: " + e.getMessage(), e);
            try {
                result.put("status", "error");
                result.put("message", "Failed to patch manifest: " + e.getMessage());
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private static Document parseXmlDocument(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private static Document parseXmlSnippet(String xml) throws Exception {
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
