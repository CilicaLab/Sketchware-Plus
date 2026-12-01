package sketchware.plus.ai;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

final class LayoutXmlEdit {
    private static final String NAMESPACES = " xmlns:android=\"http://schemas.android.com/apk/res/android\""
            + " xmlns:app=\"http://schemas.android.com/apk/res-auto\" xmlns:tools=\"http://schemas.android.com/tools\"";

    static String replaceOnce(String current, String find, String replacement) {
        if (current == null) return null;
        String searchFind = find != null ? find : "";
        String searchReplacement = replacement != null ? replacement : "";

        // Tier 1: Exact string match
        if (!searchFind.isEmpty()) {
            int start = current.indexOf(searchFind);
            if (start >= 0 && current.indexOf(searchFind, start + 1) < 0) {
                return current.substring(0, start) + searchReplacement + current.substring(start + searchFind.length());
            }
        }

        // Tier 2: Normalized line-ending match (\r\n -> \n)
        String currentLf = current.replace("\r\n", "\n");
        String findLf = searchFind.replace("\r\n", "\n");
        if (!findLf.isEmpty()) {
            int start = currentLf.indexOf(findLf);
            if (start >= 0 && currentLf.indexOf(findLf, start + 1) < 0) {
                String replacementLf = searchReplacement.replace("\r\n", "\n");
                return currentLf.substring(0, start) + replacementLf + currentLf.substring(start + findLf.length());
            }
        }

        // Tier 3: Flexible whitespace regex match
        if (!searchFind.isEmpty()) {
            String regex = buildFlexibleRegex(findLf);
            if (regex != null) {
                Pattern p = Pattern.compile(regex, Pattern.DOTALL);
                Matcher m = p.matcher(currentLf);
                if (m.find()) {
                    int start = m.start();
                    int end = m.end();
                    if (!m.find()) { // Ensure single unique match
                        String replacementLf = searchReplacement.replace("\r\n", "\n");
                        return currentLf.substring(0, start) + replacementLf + currentLf.substring(end);
                    }
                }
            }
        }

        // Tier 4: ID-based view element replacement
        String idFromFind = extractViewId(searchFind);
        String targetId = idFromFind != null ? idFromFind : extractViewId(searchReplacement);
        if (targetId != null) {
            int[] range = findViewElementRange(currentLf, targetId);
            if (range != null) {
                return currentLf.substring(0, range[0]) + searchReplacement + currentLf.substring(range[1]);
            }
        }

        // Diagnostic information on failure
        Set<String> availableIds;
        try {
            availableIds = viewTags(current).keySet();
        } catch (Exception ignored) {
            availableIds = null;
        }

        String idMsg = availableIds != null && !availableIds.isEmpty() ? " Available view IDs in layout: " + availableIds + "." : "";
        throw new IllegalArgumentException("Read the current layout using get_layout_xml and supply a matching find string or target an existing view ID." + idMsg);
    }

    private static String extractViewId(String xml) {
        if (xml == null || xml.isEmpty()) return null;
        Pattern p = Pattern.compile("android:id=[\"']@\\+?id/([^\"']+)[\"']");
        Matcher m = p.matcher(xml);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static int[] findViewElementRange(String xml, String viewId) {
        if (xml == null || viewId == null) return null;
        Pattern idPattern = Pattern.compile("android:id=[\"']@\\+?id/" + Pattern.quote(viewId) + "[\"']");
        Matcher matcher = idPattern.matcher(xml);
        if (!matcher.find()) return null;
        int idPos = matcher.start();

        int startPos = -1;
        for (int i = idPos; i >= 0; i--) {
            if (xml.charAt(i) == '<' && i + 1 < xml.length() && Character.isLetter(xml.charAt(i + 1))) {
                startPos = i;
                break;
            }
        }
        if (startPos < 0) return null;

        int tagEnd = startPos + 1;
        while (tagEnd < xml.length() && (Character.isLetterOrDigit(xml.charAt(tagEnd)) || xml.charAt(tagEnd) == '.' || xml.charAt(tagEnd) == '_')) {
            tagEnd++;
        }
        String tagName = xml.substring(startPos + 1, tagEnd);

        int depth = 0;
        int endPos = -1;
        int pos = startPos;
        Pattern tagPattern = Pattern.compile("<(/?)" + Pattern.quote(tagName) + "(?>\\s+[^>]*)?>|/>");
        Matcher tagMatcher = tagPattern.matcher(xml);
        while (tagMatcher.find(pos)) {
            String matched = tagMatcher.group(0);
            if ("/>".equals(matched) && depth == 1) {
                endPos = tagMatcher.end();
                break;
            } else if (matched != null && matched.startsWith("</")) {
                depth--;
                if (depth == 0) {
                    endPos = tagMatcher.end();
                    break;
                }
            } else if (matched != null && matched.startsWith("<")) {
                depth++;
            }
            pos = tagMatcher.end();
        }

        if (endPos > startPos) {
            return new int[]{startPos, endPos};
        }
        return null;
    }

    private static String buildFlexibleRegex(String find) {
        if (find == null || find.trim().isEmpty()) return null;
        String[] tokens = find.trim().split("\\s+");
        if (tokens.length == 0) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            if (i > 0) sb.append("\\s+");
            sb.append(Pattern.quote(tokens[i]));
        }
        return sb.toString();
    }

    // Compare the tag and its attributes only. A changed child doesn't make its
    // parent lose designer-only properties that aren't represented in XML.
    static Set<String> unchangedViews(String before, String after) throws Exception {
        var old = viewTags(before);
        var next = viewTags(after);
        old.entrySet().removeIf(entry -> !entry.getValue().isEqualNode(next.get(entry.getKey())));
        return old.keySet();
    }

    private static Map<String, Node> viewTags(String xml) throws Exception {
        Document doc = parse(xml);
        var tags = new HashMap<String, Node>();
        var nodes = doc.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            String id = element.getAttribute("android:id");
            if (!id.isEmpty()) tags.put(id.substring(id.lastIndexOf('/') + 1), element.cloneNode(false));
        }
        return tags;
    }

    private static Document parse(String xml) throws Exception {
        if (xml.contains("<!DOCTYPE")) throw new IllegalArgumentException("Layout XML cannot contain a DOCTYPE.");
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    static String prepare(String xml, String originalClass, Map<String, String> defaults) throws Exception {
        Document doc = parse("<wrapper" + NAMESPACES + ">" + xml + "</wrapper>");
        Element wrapper = doc.getDocumentElement();
        Element first = null;
        int count = 0;
        for (Node n = wrapper.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element element) {
                if (first == null) first = element;
                count++;
            } else if (n.getNodeType() == Node.TEXT_NODE && !n.getNodeValue().trim().isEmpty()) {
                throw new IllegalArgumentException("Unexpected text outside a layout element.");
            }
        }
        if (first == null) throw new IllegalArgumentException("The layout contains no views.");
        String tag = first.getTagName();
        if (tag.equals("manifest") || tag.equals("resources")) throw new IllegalArgumentException("Expected layout XML.");
        Element root;
        if (count == 1 && (tag.equals(originalClass) || tag.endsWith("Layout") || tag.endsWith("ScrollView")
                || tag.endsWith("CardView") || tag.endsWith("ViewGroup") || tag.endsWith("RadioGroup"))) {
            root = first;
        } else {
            root = doc.createElement(originalClass);
            while (wrapper.hasChildNodes()) root.appendChild(wrapper.getFirstChild());
        }
        for (var entry : defaults.entrySet()) {
            String name = entry.getKey();
            if (!root.hasAttribute(name) && !name.startsWith("xmlns")) {
                int colon = name.indexOf(':');
                String ns = colon < 0 ? null : wrapper.lookupNamespaceURI(name.substring(0, colon));
                root.setAttributeNS(ns, name, entry.getValue());
            }
        }
        for (String prefix : new String[]{"android", "app", "tools"}) {
            if (!root.hasAttribute("xmlns:" + prefix)) {
                root.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:" + prefix, wrapper.lookupNamespaceURI(prefix));
            }
        }
        var transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        StringWriter output = new StringWriter();
        transformer.transform(new DOMSource(root), new StreamResult(output));
        return output.toString();
    }
}
