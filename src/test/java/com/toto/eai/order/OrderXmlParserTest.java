package com.toto.eai.order;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderXmlParserTest {
    private static final String HONG =
            "<HEADER><USER_ID>U1</USER_ID><NAME>홍</NAME><ADDRESS>서울</ADDRESS></HEADER>";

    private static String item(String userId, String itemId, String price) {
        return "<ITEM><USER_ID>" + userId + "</USER_ID><ITEM_ID>" + itemId
                + "</ITEM_ID><ITEM_NAME>컵</ITEM_NAME><PRICE>" + price + "</PRICE></ITEM>";
    }

    /** "USER/ITEM=STATUS" 목록 */
    private static List<String> statuses(String xml) {
        return new OrderXmlParser().parse(xml).stream()
                .map(l -> l.sourceKey() + "=" + l.status()).toList();
    }

    @Test
    void joinsByUserIdAndMarksUnmatched() {
        assertEquals(List.of("U1/I1=SUCCESS", "U9/I2=FAIL: NO HEADER", "U2/?=FAIL: NO ITEM"),
                statuses(HONG + "<HEADER><USER_ID>U2</USER_ID><NAME>김</NAME><ADDRESS>부산</ADDRESS></HEADER>"
                        + item("U1", "I1", "1") + item("U9", "I2", "2")));
    }

    @Test
    void listsEveryMissingValue() {
        assertEquals(List.of("U1/?=FAIL: NO ITEM_ID, NO PRICE", "U1/I2=SUCCESS", "?/I3=FAIL: NO USER_ID"),
                statuses(HONG + item("U1", "", "") + item("U1", "I2", "2") + item("", "I3", "3")));
    }

    @Test
    void duplicateHeaderIsNotGuessed() {
        assertEquals(List.of("U1/I1=FAIL: DUPLICATE HEADER"), statuses(HONG + HONG + item("U1", "I1", "1")));
    }

    @Test
    void cutsTooLongValueToFitColumn() {
        OrderLine l = new OrderXmlParser().parse(HONG.replace("서울", "가".repeat(40)) + item("U1", "I1", "1")).get(0);
        assertEquals("FAIL: ADDRESS TOO LONG", l.status());
        assertEquals("가".repeat(33), l.address());
        assertEquals(100, OrderStatus.fail("X".repeat(200)).length());
    }

    @Test
    void refusesXmlWithoutOrders() {
        assertThrows(IllegalArgumentException.class, () -> new OrderXmlParser().parse("<FOO/>"));
    }

    @Test
    void generatesNextIds() {
        assertEquals(Arrays.asList("A999", "B000"), OrderIdGenerator.next("A998", 2));
    }
}
