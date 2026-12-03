package com.youthmate.domain.policy.collect;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

// 복지로 응답은 XML만 제공한다. 새 의존성 없이 JDK 파서를 쓰고, 외부 엔티티·DTD는 막는다
public final class BokjiroXml {

    /** fields: 값이 있는 하위 요소, lists: 하위 요소를 가진 요소(같은 이름은 모아서) */
    public record Entry(Map<String, String> fields, Map<String, List<Entry>> lists) {

        /** 비어 있으면 null */
        public String get(String name) {
            String value = fields.get(name);
            return value == null || value.isBlank() ? null : value;
        }

        public List<Entry> list(String name) {
            return lists.getOrDefault(name, List.of());
        }
    }

    private BokjiroXml() {
    }

    public static Entry parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            return toEntry(document.getDocumentElement());
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalStateException("복지로 응답을 읽지 못했습니다: " + e.getClass().getSimpleName());
        }
    }

    private static Entry toEntry(Element element) {
        Map<String, String> fields = new LinkedHashMap<>();
        Map<String, List<Entry>> lists = new LinkedHashMap<>();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (!(child instanceof Element e)) {
                continue;
            }
            if (hasElementChild(e)) {
                lists.computeIfAbsent(e.getTagName(), k -> new ArrayList<>()).add(toEntry(e));
            } else {
                fields.put(e.getTagName(), e.getTextContent().strip());
            }
        }
        return new Entry(fields, lists);
    }

    private static boolean hasElementChild(Element element) {
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element) {
                return true;
            }
        }
        return false;
    }
}
