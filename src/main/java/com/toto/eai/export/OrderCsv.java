package com.toto.eai.export;

import com.toto.eai.order.OrderRow;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class OrderCsv {
    private OrderCsv() {}

    /** 회계팀이 엑셀로 바로 열어도 한글이 깨지지 않도록 BOM을 붙인 UTF-8 */
    public static byte[] write(List<OrderRow> rows) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append(line("주문번호", "고객ID", "고객명", "주소", "상품ID", "상품명", "금액"));
        for (OrderRow r : rows) {
            sb.append(line(r.orderId(), r.userId(), r.name(), r.address(),
                    r.itemId(), r.itemName(), r.price()));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String line(String... values) {
        return Stream.of(values).map(OrderCsv::escape).collect(Collectors.joining(",")) + "\r\n";
    }

    private static String escape(String v) {
        if (v == null) {
            return "";
        }
        return v.matches("(?s).*[\",\r\n].*") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }
}
