package com.toto.eai.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class OrderXmlParserTest {
    private final OrderXmlParser parser = new OrderXmlParser();

    @Test
    void joinsByUserIdAndReportsUnmatched() {
        var r = parser.parse("""
                <HEADER><USER_ID>U1</USER_ID><NAME>홍</NAME><ADDRESS>서울</ADDRESS></HEADER>
                <HEADER><USER_ID>U2</USER_ID><NAME>김</NAME><ADDRESS>부산</ADDRESS></HEADER>
                <ITEM><USER_ID>U1</USER_ID><ITEM_ID>I1</ITEM_ID><ITEM_NAME>컵</ITEM_NAME><PRICE>1</PRICE></ITEM>
                <ITEM><USER_ID>U9</USER_ID><ITEM_ID>I2</ITEM_ID><ITEM_NAME>책</ITEM_NAME><PRICE>2</PRICE></ITEM>
                """);
        assertEquals(List.of("U1/I1"), r.lines().stream().map(OrderLine::sourceKey).toList());
        assertEquals(List.of("U9/I2", "U2"),
                r.rejected().stream().map(OrderXmlParser.Rejection::sourceKey).toList());
    }

    @Test
    void rejectsOnlyTheInvalidItem() {
        var r = parser.parse("""
                <HEADER><USER_ID>U1</USER_ID><NAME>홍</NAME><ADDRESS>서울</ADDRESS></HEADER>
                <ITEM><USER_ID>U1</USER_ID><ITEM_ID>I1</ITEM_ID><ITEM_NAME>컵</ITEM_NAME><PRICE></PRICE></ITEM>
                <ITEM><USER_ID>U1</USER_ID><ITEM_ID>I2</ITEM_ID><ITEM_NAME>책</ITEM_NAME><PRICE>2</PRICE></ITEM>
                """);
        assertEquals(1, r.lines().size());
        assertEquals(List.of(new OrderXmlParser.Rejection("U1/I1", "ITEM의 PRICE 값이 없습니다")),
                r.rejected());
    }

    @Test
    void refusesXmlWithoutOrders() {
        assertThrows(IllegalArgumentException.class, () -> parser.parse("<FOO/>"));
    }

    @Test
    void generatesNextIds() {
        assertEquals(List.of("A999", "B000"), OrderIdGenerator.next("A998", 2));
    }
}
