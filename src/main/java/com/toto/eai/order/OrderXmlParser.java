package com.toto.eai.order;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@Component
public class OrderXmlParser {
    /** sourceKey: ITEM은 USER_ID/ITEM_ID, HEADER는 USER_ID. 값이 없으면 ? */
    public record Rejection(String sourceKey, String reason) {}

    public record Result(List<OrderLine> lines, List<Rejection> rejected) {}

    /** XML 자체를 읽을 수 없으면 예외, 개별 주문의 문제는 rejected에 사유를 담는다 */
    public Result parse(String xml) {
        // 루트 태그가 없는 XML이므로 선언을 떼고 감싼다
        String body = xml.replaceFirst("^\\uFEFF?\\s*<\\?xml[^>]*\\?>", "");
        Element root = read("<ROOT>" + body + "</ROOT>");
        List<Element> headerList = children(root, "HEADER");
        List<Element> items = children(root, "ITEM");
        if (headerList.isEmpty() && items.isEmpty()) {
            throw new IllegalArgumentException("HEADER와 ITEM이 없습니다");
        }

        List<Rejection> rejected = new ArrayList<>();
        Map<String, Element> headers = new LinkedHashMap<>();
        for (Element h : headerList) {
            String userId = raw(h, "USER_ID");
            if (userId.isEmpty()) {
                rejected.add(new Rejection("?", "HEADER의 USER_ID가 없습니다"));
            } else if (headers.put(userId, h) != null) {
                throw new IllegalArgumentException("HEADER의 USER_ID 중복: " + userId);
            }
        }

        List<OrderLine> lines = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Element item : items) {
            String userId = raw(item, "USER_ID");
            used.add(userId);
            try {
                String itemId = text(item, "ITEM_ID");
                Element h = headers.get(text(item, "USER_ID"));
                if (h == null) {
                    throw new IllegalArgumentException("USER_ID가 일치하는 HEADER가 없습니다");
                }
                lines.add(new OrderLine(userId, itemId, text(h, "NAME"), text(h, "ADDRESS"),
                        text(item, "ITEM_NAME"), text(item, "PRICE")));
            } catch (IllegalArgumentException e) {
                rejected.add(new Rejection(orUnknown(userId) + "/" + orUnknown(raw(item, "ITEM_ID")),
                        e.getMessage()));
            }
        }
        for (String userId : headers.keySet()) {
            if (!used.contains(userId)) {
                rejected.add(new Rejection(userId, "USER_ID가 일치하는 ITEM이 없습니다"));
            }
        }
        return new Result(lines, rejected);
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

    private static String raw(Element e, String tag) {
        NodeList n = e.getElementsByTagName(tag);
        return n.getLength() == 0 ? "" : n.item(0).getTextContent().strip();
    }

    private static String text(Element e, String tag) {
        String v = raw(e, tag);
        if (v.isEmpty()) {
            throw new IllegalArgumentException(e.getTagName() + "의 " + tag + " 값이 없습니다");
        }
        int bytes = v.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > 100) {
            throw new IllegalArgumentException(
                    e.getTagName() + "의 " + tag + "가 100바이트를 초과합니다 (" + bytes + "바이트)");
        }
        return v;
    }

    private static String orUnknown(String v) {
        return v.isEmpty() ? "?" : v;
    }
}
