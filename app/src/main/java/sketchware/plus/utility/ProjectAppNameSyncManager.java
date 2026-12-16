package sketchware.plus.utility;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import a.a.a.lC;
import a.a.a.wq;
import a.a.a.yB;
import sketchware.plus.activities.resourceseditor.ResourcesEditorActivity;

public class ProjectAppNameSyncManager {

    /**
     * Performs two-way synchronization between project metadata `my_app_name`
     * and `strings.xml` `<string name="app_name">`.
     *
     * @param sc_id Project ID
     */
    public static void sync(String sc_id) {
        if (sc_id == null || sc_id.isEmpty()) return;

        HashMap<String, Object> metadata = lC.b(sc_id);
        if (metadata == null) return;

        String metadataAppName = yB.c(metadata, "my_app_name");
        String stringsFilePath = wq.b(sc_id) + "/files/resource/values/strings.xml";

        if (FileUtil.isExistFile(stringsFilePath)) {
            String xmlContent = FileUtil.readFile(stringsFilePath);
            String xmlAppName = extractAppNameFromXml(xmlContent);

            if (xmlAppName != null && !xmlAppName.isEmpty()) {
                if (!xmlAppName.equals(metadataAppName)) {
                    // Update project metadata to match strings.xml app_name
                    metadata.put("my_app_name", xmlAppName);
                    lC.b(sc_id, metadata);
                }
            } else {
                // app_name key missing in existing strings.xml; insert it
                updateStringsXmlAppName(sc_id, metadataAppName);
            }
        } else {
            // strings.xml missing; create it with metadata app_name
            updateStringsXmlAppName(sc_id, metadataAppName);
        }
    }

    /**
     * Updates or creates `<string name="app_name">` in `strings.xml` with `newAppName`.
     */
    public static void updateStringsXmlAppName(String sc_id, String newAppName) {
        if (sc_id == null || sc_id.isEmpty() || newAppName == null) return;

        String baseDir = wq.b(sc_id) + "/files/resource/values/";
        FileUtil.makeDir(baseDir);
        String stringsFilePath = baseDir + "strings.xml";

        if (FileUtil.isExistFile(stringsFilePath)) {
            String xmlContent = FileUtil.readFile(stringsFilePath);
            String updatedContent = insertOrReplaceAppNameInXml(xmlContent, newAppName);
            FileUtil.writeFile(stringsFilePath, updatedContent);
        } else {
            String initialXml = "<resources>\n" +
                    "    <string name=\"app_name\">" + ResourcesEditorActivity.escapeXml(newAppName) + "</string>\n" +
                    "</resources>";
            FileUtil.writeFile(stringsFilePath, initialXml);
        }
    }

    /**
     * Updates `my_app_name` in project metadata for `sc_id`.
     */
    public static void updateMetadataAppName(String sc_id, String newAppName) {
        if (sc_id == null || sc_id.isEmpty() || newAppName == null) return;

        HashMap<String, Object> metadata = lC.b(sc_id);
        if (metadata != null) {
            String current = yB.c(metadata, "my_app_name");
            if (!newAppName.equals(current)) {
                metadata.put("my_app_name", newAppName);
                lC.b(sc_id, metadata);
            }
        }
    }

    /**
     * Extracts `<string name="app_name">` value from raw XML string using DOM parser.
     */
    public static String extractAppNameFromXml(String xmlString) {
        if (xmlString == null || xmlString.trim().isEmpty()) return null;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            ByteArrayInputStream input = new ByteArrayInputStream(xmlString.getBytes(StandardCharsets.UTF_8));
            Document doc = builder.parse(new InputSource(input));
            doc.getDocumentElement().normalize();
            NodeList childNodes = doc.getDocumentElement().getChildNodes();
            for (int i = 0; i < childNodes.getLength(); i++) {
                Node node = childNodes.item(i);
                if (node.getNodeType() == Node.ELEMENT_NODE && node.getNodeName().equals("string")) {
                    Element element = (Element) node;
                    if ("app_name".equals(element.getAttribute("name"))) {
                        return element.getTextContent().replace("\\", "");
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Inserts or replaces `<string name="app_name">` in an existing XML string.
     */
    private static String insertOrReplaceAppNameInXml(String xmlContent, String newAppName) {
        String escapedAppName = ResourcesEditorActivity.escapeXml(newAppName);
        if (xmlContent.contains("name=\"app_name\"")) {
            return xmlContent.replaceAll("(<string\\s+name=\"app_name\">)(.*?)(</string>)", "$1" + java.util.regex.Matcher.quoteReplacement(escapedAppName) + "$3");
        } else {
            int endTagIndex = xmlContent.lastIndexOf("</resources>");
            if (endTagIndex != -1) {
                String tagToInsert = "    <string name=\"app_name\">" + escapedAppName + "</string>\n";
                return xmlContent.substring(0, endTagIndex) + tagToInsert + xmlContent.substring(endTagIndex);
            } else {
                return "<resources>\n    <string name=\"app_name\">" + escapedAppName + "</string>\n</resources>";
            }
        }
    }
}
