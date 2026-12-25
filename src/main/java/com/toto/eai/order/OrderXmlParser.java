package com.toto.eai.order;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@Component
public class OrderXmlParser {
    public record Result(List<OrderLine> lines, List<String> itemsWithoutHeader,
                         List<String> headersWithoutItem) {}

    public Result parse(String xml) {
        // 루트 태그가 없는 XML이므로 선언을 떼고 감싼다
        String body = xml.replaceFirst("^\\uFEFF?\\s*<\\?xml[^>]*\\?>", "");
        Element root = read("<ROOT>" + body + "</ROOT>");

        Map<String, Element> headers = new LinkedHashMap<>();
        for (Element h : children(root, "HEADER")) {
            if (headers.put(text(h, "USER_ID"), h) != null) {
                throw new IllegalArgumentException("HEADER의 USER_ID 중복: " + text(h, "USER_ID"));
            }
        }
        List<OrderLine> lines = new ArrayList<>();
        List<String> orphans = new ArrayList<>();
        for (Element item : children(root, "ITEM")) {
            String userId = text(item, "USER_ID");
            String itemId = text(item, "ITEM_ID");
            Element h = headers.get(userId);
            if (h == null) {
                orphans.add(userId + "/" + itemId);
                continue;
            }
            lines.add(new OrderLine(userId, itemId, text(h, "NAME"), text(h, "ADDRESS"),
                    text(item, "ITEM_NAME"), text(item, "PRICE")));
        }
        Set<String> used = lines.stream().map(OrderLine::userId).collect(Collectors.toSet());
        List<String> empty = headers.keySet().stream().filter(id -> !used.contains(id)).toList();
        return new Result(lines, orphans, empty);
    }

    private Element read(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); // XXE 차단
            return f.newDocumentBuilder()
                    .parse(new InputSource(new StringReader(xml))).getDocumentElement();
        } catch (Exception e) {
            throw new IllegalArgumentException("XML 형식 오류: " + e.getMessage(), e);
        }
    }

    private static List<Element> children(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        List<Element> list = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            list.add((Element) nodes.item(i));
        }
        return list;
    }

    private static String text(Element e, String tag) {
        NodeList n = e.getElementsByTagName(tag);
        String v = n.getLength() == 0 ? "" : n.item(0).getTextContent().strip();
        if (v.isEmpty() || v.getBytes(StandardCharsets.UTF_8).length > 100) {
            throw new IllegalArgumentException(tag + " 값이 없거나 100바이트를 초과합니다");
        }
        return v;
    }
}
