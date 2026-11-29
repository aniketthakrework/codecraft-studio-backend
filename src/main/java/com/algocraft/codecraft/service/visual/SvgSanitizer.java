package com.algocraft.codecraft.service.visual;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Makes AI-written SVG safe to render: no DOCTYPE/entities (XXE), no scripts or embedded content,
 * no event handlers, and no references to anything outside the document (so rendering can never
 * fetch a URL). Throws {@link IllegalArgumentException} when the markup is not usable SVG.
 */
public final class SvgSanitizer {

  private static final String SVG_NS = "http://www.w3.org/2000/svg";
  private static final Set<String> FORBIDDEN_ELEMENTS =
      Set.of(
          "script", "foreignobject", "iframe", "object", "embed", "image", "audio", "video",
          "animation", "handler", "listener", "set", "animate", "animatemotion",
          "animatetransform", "animatecolor");
  /** url(...) pointing anywhere but an element of this document. */
  private static final Pattern EXTERNAL_URL =
      Pattern.compile("url\\(\\s*['\"]?\\s*(?!#)", Pattern.CASE_INSENSITIVE);
  private static final Pattern IMPORT = Pattern.compile("@import", Pattern.CASE_INSENSITIVE);
  private static final int MAX_CHARS = 200_000;

  private SvgSanitizer() {}

  public static String sanitize(String markup) {
    if (markup == null || markup.isBlank()) {
      throw new IllegalArgumentException("SVG is empty");
    }
    if (markup.length() > MAX_CHARS) {
      throw new IllegalArgumentException("SVG is too large");
    }
    Document doc = parse(stripFences(markup));
    Element root = doc.getDocumentElement();
    if (!"svg".equals(localName(root))) {
      throw new IllegalArgumentException("Root element is <" + root.getNodeName() + ">, not <svg>");
    }
    clean(root);
    if (!root.hasAttribute("xmlns") && root.getNamespaceURI() == null) {
      root.setAttribute("xmlns", SVG_NS);
    }
    if (!root.hasAttribute("viewBox")) {
      root.setAttribute(
          "viewBox", "0 0 " + VisualStyleGuide.WIDTH + " " + VisualStyleGuide.HEIGHT);
    }
    root.setAttribute("width", String.valueOf(VisualStyleGuide.WIDTH));
    root.setAttribute("height", String.valueOf(VisualStyleGuide.HEIGHT));
    return serialize(doc);
  }

  /** Models sometimes wrap markup in ```svg fences. */
  private static String stripFences(String s) {
    String t = s.strip();
    if (t.startsWith("```")) {
      t = t.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
    }
    return t;
  }

  private static void clean(Element element) {
    List<Element> remove = new ArrayList<>();
    NodeList children = element.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node child = children.item(i);
      if (child.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE
          || child.getNodeType() == Node.ENTITY_REFERENCE_NODE) {
        element.removeChild(child);
        i--;
        continue;
      }
      if (child instanceof Element e) {
        String name = localName(e).toLowerCase(Locale.ROOT);
        if (FORBIDDEN_ELEMENTS.contains(name)
            || ("style".equals(name) && unsafeCss(e.getTextContent()))) {
          remove.add(e);
        } else {
          clean(e);
        }
      }
    }
    remove.forEach(element::removeChild);

    NamedNodeMap attributes = element.getAttributes();
    for (int i = attributes.getLength() - 1; i >= 0; i--) {
      Attr a = (Attr) attributes.item(i);
      String name = (a.getLocalName() == null ? a.getName() : a.getLocalName()).toLowerCase(Locale.ROOT);
      String value = a.getValue().strip();
      boolean unsafe =
          name.startsWith("on")
              || value.toLowerCase(Locale.ROOT).contains("javascript:")
              || ("href".equals(name) && !value.startsWith("#"))
              || unsafeCss(value);
      if (unsafe) {
        element.removeAttributeNode(a);
      }
    }
  }

  private static boolean unsafeCss(String css) {
    return css != null && (EXTERNAL_URL.matcher(css).find() || IMPORT.matcher(css).find());
  }

  private static String localName(Node n) {
    return n.getLocalName() == null ? n.getNodeName() : n.getLocalName();
  }

  private static Document parse(String markup) {
    try {
      DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
      f.setNamespaceAware(true);
      f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      f.setFeature("http://xml.org/sax/features/external-general-entities", false);
      f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      f.setXIncludeAware(false);
      f.setExpandEntityReferences(false);
      DocumentBuilder builder = f.newDocumentBuilder();
      builder.setErrorHandler(null);
      return builder.parse(new InputSource(new StringReader(markup)));
    } catch (Exception e) {
      throw new IllegalArgumentException("SVG is not well-formed: " + e.getMessage(), e);
    }
  }

  private static String serialize(Document doc) {
    try {
      TransformerFactory tf = TransformerFactory.newInstance();
      tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      Transformer t = tf.newTransformer();
      t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
      StringWriter out = new StringWriter();
      t.transform(new DOMSource(doc), new StreamResult(out));
      return out.toString();
    } catch (Exception e) {
      throw new IllegalArgumentException("Cannot serialise SVG: " + e.getMessage(), e);
    }
  }
}
