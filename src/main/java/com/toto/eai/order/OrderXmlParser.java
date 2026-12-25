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

/** HEADER와 ITEM을 USER_ID로 결합한다. 짝이 없거나 값이 잘못된 건도 사유를 붙여 돌려준다 */
@Component
public class OrderXmlParser {
    private static final int MAX_BYTES = 100; // VARCHAR2(100)

    /** XML 자체를 읽을 수 없을 때만 예외를 던진다 */
    public List<OrderLine> parse(String xml) {
        // 루트 태그가 없는 XML이므로 선언을 떼고 감싼다
        String body = xml.replaceFirst("^\\uFEFF?\\s*<\\?xml[^>]*\\?>", "");
        Element root = read("<ROOT>" + body + "</ROOT>");
        List<Element> headerList = children(root, "HEADER");
        List<Element> items = children(root, "ITEM");
        if (headerList.isEmpty() && items.isEmpty()) {
            throw new IllegalArgumentException("HEADER와 ITEM이 없습니다");
        }

        Map<String, Element> headers = new LinkedHashMap<>();
        Set<String> duplicated = new HashSet<>();
        for (Element h : headerList) {
            String userId = raw(h, "USER_ID");
            if (userId != null && headers.putIfAbsent(userId, h) != null) {
                duplicated.add(userId);
            }
        }

        List<OrderLine> lines = new ArrayList<>();
        Set<String> ordered = new HashSet<>();
        for (Element item : items) {
            String userId = raw(item, "USER_ID");
            ordered.add(userId);
            if (userId == null) {
                lines.add(line(null, item, null, "NO USER_ID"));
            } else if (duplicated.contains(userId)) {
                // 어느 주소가 맞는지 알 수 없으므로 고객 정보를 채우지 않는다
                lines.add(line(userId, item, null, "DUPLICATE HEADER"));
            } else {
                Element h = headers.get(userId);
                lines.add(line(userId, item, h, h == null ? "NO HEADER" : null));
            }
        }
        for (Element h : headerList) {
            String userId = raw(h, "USER_ID");
            if (userId == null || !ordered.contains(userId)) {
                lines.add(line(userId, null, h, userId == null ? "NO USER_ID" : "NO ITEM"));
            }
        }
        return lines;
    }

    private static OrderLine line(String userId, Element item, Element header, String joinError) {
        List<String> problems = new ArrayList<>();
        if (joinError != null) {
            problems.add(joinError);
        }
        // 결합 오류가 있으면 빈 값은 그 결과이므로 따로 적지 않는다
        boolean required = joinError == null;
        String user = check("USER_ID", userId, required, problems);
        String itemId = check("ITEM_ID", raw(item, "ITEM_ID"), required, problems);
        String name = check("NAME", raw(header, "NAME"), required, problems);
        String address = check("ADDRESS", raw(header, "ADDRESS"), required, problems);
        String itemName = check("ITEM_NAME", raw(item, "ITEM_NAME"), required, problems);
        String price = check("PRICE", raw(item, "PRICE"), required, problems);
        return new OrderLine(user, itemId, name, address, itemName, price,
                problems.isEmpty() ? null : String.join(", ", problems));
    }

    /** 문제가 있으면 problems에 적고, 너무 긴 값은 저장할 수 있게 자른다 */
    private static String check(String tag, String value, boolean required, List<String> problems) {
        if (value == null) {
            if (required) {
                problems.add("NO " + tag);
            }
            return null;
        }
        if (value.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES) {
            return value;
        }
        problems.add(tag + " TOO LONG");
        StringBuilder cut = new StringBuilder();
        int bytes = 0;
        for (int cp : value.codePoints().toArray()) {
            String s = Character.toString(cp);
            bytes += s.getBytes(StandardCharsets.UTF_8).length;
            if (bytes > MAX_BYTES) {
                break;
            }
            cut.append(s);
        }
        return cut.toString();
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

    /** 값이 없거나 비어 있으면 null */
    private static String raw(Element e, String tag) {
        NodeList n = e == null ? null : e.getElementsByTagName(tag);
        String v = n == null || n.getLength() == 0 ? "" : n.item(0).getTextContent().strip();
        return v.isEmpty() ? null : v;
    }
}
