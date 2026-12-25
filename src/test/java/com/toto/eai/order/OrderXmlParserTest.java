package com.toto.eai.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class OrderXmlParserTest {
    @Test
    void joinsByUserIdAndReportsUnmatched() {
        var r = new OrderXmlParser().parse("""
                <HEADER><USER_ID>U1</USER_ID><NAME>홍</NAME><ADDRESS>서울</ADDRESS></HEADER>
                <HEADER><USER_ID>U2</USER_ID><NAME>김</NAME><ADDRESS>부산</ADDRESS></HEADER>
                <ITEM><USER_ID>U1</USER_ID><ITEM_ID>I1</ITEM_ID><ITEM_NAME>컵</ITEM_NAME><PRICE>1</PRICE></ITEM>
                <ITEM><USER_ID>U9</USER_ID><ITEM_ID>I2</ITEM_ID><ITEM_NAME>책</ITEM_NAME><PRICE>2</PRICE></ITEM>
                """);
        assertEquals(1, r.lines().size());
        assertEquals(List.of("U9/I2"), r.itemsWithoutHeader());
        assertEquals(List.of("U2"), r.headersWithoutItem());
        assertEquals(List.of("A999", "B000"), OrderIdGenerator.next("A998", 2));
    }
}
