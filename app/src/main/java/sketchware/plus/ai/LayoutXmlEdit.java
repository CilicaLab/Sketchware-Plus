package sketchware.plus.ai;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

final class LayoutXmlEdit {
    private static final String NAMESPACES = " xmlns:android=\"http://schemas.android.com/apk/res/android\""
            + " xmlns:app=\"http://schemas.android.com/apk/res-auto\" xmlns:tools=\"http://schemas.android.com/tools\"";

    static String replaceOnce(String current, String find, String replacement) {
        int start = current.indexOf(find);
        if (find.isEmpty() || start < 0 || current.indexOf(find, start + 1) >= 0) {
            throw new IllegalArgumentException("Read the current layout and supply a find string that matches exactly once.");
        }
        return current.substring(0, start) + replacement + current.substring(start + find.length());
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
