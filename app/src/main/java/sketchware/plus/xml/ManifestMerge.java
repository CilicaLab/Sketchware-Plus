package sketchware.plus.xml;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

/** Replays generator changes since the editor was opened onto the user's document. */
public final class ManifestMerge {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    private static Element parse(String xml) throws Exception {
        if (xml.contains("<!DOCTYPE")) {
            throw new IllegalArgumentException("Manifest XML cannot contain a document type declaration.");
        }
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        Element root = doc.getDocumentElement();
        if (!"manifest".equals(root.getTagName()) || root.getNamespaceURI() != null
                || children(root).getOrDefault("application", List.of()).size() != 1) {
            throw new IllegalArgumentException("Expected a <manifest> with one direct <application> child.");
        }
        return root;
    }

    public static void validate(String xml) throws Exception {
        parse(xml);
    }

    public static String merge(String baseline, String edited, String generated) throws Exception {
        Element result = parse(edited);
        if (baseline.equals(generated)) return edited;
        Element base = parse(baseline);
        Element fresh = parse(generated);
        mergeElement(base, result, fresh);
        StringWriter output = new StringWriter();
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        transformer.transform(new DOMSource(result.getOwnerDocument()), new StreamResult(output));
        String xml = output.toString();
        validate(xml);
        return xml;
    }

    private static String key(Node node) {
        String local = node.getLocalName();
        return node.getNamespaceURI() == null ? local : "{" + node.getNamespaceURI() + "}" + local;
    }

    private static Map<String, List<Element>> children(Element parent) {
        Map<String, List<Element>> groups = new LinkedHashMap<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child) {
                groups.computeIfAbsent(childKey(child), ignored -> new ArrayList<>()).add(child);
            }
        }
        return groups;
    }

    private static String childKey(Element child) {
        String tag = key(child);
        String name = child.getAttributeNS(ANDROID, "name");
        return name.isEmpty() || tag.equals("application") ? tag : tag + "#" + name;
    }

    // An intent-filter or data element has no stable name. Distinct additions from the
    // editor and the generator must remain separate, even when both are the first one.
    private static boolean mergeRepeatedAdditions(List<Element> old, List<Element> user,
                                                  List<Element> next, Element parent) {
        List<Element> additions = new ArrayList<>(next);
        List<Element> userAdditions = new ArrayList<>(user);
        for (Element child : old) {
            if (!removeEqual(additions, child)) return false;
            removeEqual(userAdditions, child);
        }
        for (Element child : additions) {
            if (!removeEqual(userAdditions, child)) {
                parent.appendChild(parent.getOwnerDocument().importNode(child, true));
            }
        }
        return true;
    }

    private static boolean removeEqual(List<Element> items, Element match) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEqualNode(match)) {
                items.remove(i);
                return true;
            }
        }
        return false;
    }

    private static Map<String, Attr> attributes(Element e) {
        Map<String, Attr> attrs = new LinkedHashMap<>();
        for (int i = 0; i < e.getAttributes().getLength(); i++) {
            Attr attr = (Attr) e.getAttributes().item(i);
            attrs.put(key(attr), attr);
        }
        return attrs;
    }

    private static String value(Attr attr) {
        return attr == null ? null : attr.getValue();
    }

    private static boolean equalGroups(List<Element> left, List<Element> right) {
        if (left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!left.get(i).isEqualNode(right.get(i))) return false;
        }
        return true;
    }

    private static void mergeElement(Element base, Element edited, Element fresh) {
        var oldAttrs = attributes(base);
        var userAttrs = attributes(edited);
        var newAttrs = attributes(fresh);
        var keys = new LinkedHashSet<>(oldAttrs.keySet());
        keys.addAll(newAttrs.keySet());
        for (String key : keys) {
            Attr old = oldAttrs.get(key), user = userAttrs.get(key), next = newAttrs.get(key);
            if (Objects.equals(value(old), value(next)) || !Objects.equals(value(old), value(user))) continue;
            if (next == null) edited.removeAttributeNode(user);
            else edited.setAttributeNS(next.getNamespaceURI(), next.getName(), next.getValue());
        }

        var original = children(base);
        var manual = children(edited);
        var current = children(fresh);
        var ids = new LinkedHashSet<>(current.keySet());
        ids.addAll(original.keySet());
        for (String id : ids) {
            var old = original.getOrDefault(id, List.of());
            var user = manual.getOrDefault(id, List.of());
            var next = current.getOrDefault(id, List.of());
            if (equalGroups(old, next) || equalGroups(user, next)) continue;
            if ((id.equals("intent-filter") || id.equals("data") || id.equals("intent"))
                    && next.size() > old.size() && mergeRepeatedAdditions(old, user, next, edited)) continue;
            if (equalGroups(old, user)) {
                // Insert before the next surviving generated sibling (e.g. an activity-alias).
                Node anchor = user.isEmpty() ? nextSiblingAnchor(next.get(0), manual) : user.get(0);
                for (Element child : next) {
                    edited.insertBefore(edited.getOwnerDocument().importNode(child, true), anchor);
                }
                for (Element child : user) edited.removeChild(child);
            } else if (user.size() == 1 && next.size() == 1 && old.size() <= 1) {
                Element ancestor = old.isEmpty() ? base.getOwnerDocument().createElement("empty") : old.get(0);
                mergeElement(ancestor, user.get(0), next.get(0));
            } else if (!user.isEmpty()) {
                throw new IllegalStateException("Both the project and your edits changed " + id
                        + " under <" + edited.getTagName() + ">. Review your saved edits in AndroidManifest Manager.");
            }
        }
    }

    private static Node nextSiblingAnchor(Element added, Map<String, List<Element>> manual) {
        for (Node node = added.getNextSibling(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child) {
                for (Element candidate : manual.getOrDefault(childKey(child), List.of())) {
                    if (candidate.getParentNode() != null) return candidate;
                }
            }
        }
        return null;
    }
}
