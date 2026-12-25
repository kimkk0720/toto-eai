package com.toto.eai.order;

import static org.junit.jupiter.api.Assertions.*;

import com.toto.eai.history.*;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/** 실제 DB 대신 메모리 ORDER_TB로 IF-01 전체 흐름과 이력을 확인한다 */
@SpringBootTest
@ActiveProfiles("local")
class OrderReceiverTest {
    @Autowired OrderReceiver receiver;
    @Autowired HistoryRepository history;
    @Autowired JdbcTemplate orderDb;
    @MockitoSpyBean OrderService service;

    private final String trace = UUID.randomUUID().toString();

    private static String xml(String... itemIds) {
        StringBuilder sb = new StringBuilder(
                "<HEADER><USER_ID>U1</USER_ID><NAME>홍</NAME><ADDRESS>서울</ADDRESS></HEADER>");
        for (String id : itemIds) {
            sb.append("<ITEM><USER_ID>U1</USER_ID><ITEM_ID>").append(id)
                    .append("</ITEM_ID><ITEM_NAME>컵</ITEM_NAME><PRICE>1</PRICE></ITEM>");
        }
        return sb.toString();
    }

    private int orderCount() {
        return orderDb.queryForObject("SELECT COUNT(*) FROM ORDER_TB", Integer.class);
    }

    private List<HistoryEntry> saves(String sourceKey) {
        return history.search(trace, sourceKey, null, 100).stream()
                .filter(e -> e.stage() == Stage.SAVE).toList();
    }

    @Test
    void savedOrderShowsEveryStageOfThatOrderOnly() {
        String id = receiver.receive(trace, xml("I1", "I2"), false).orderIds().get(0);
        List<HistoryEntry> h = history.findByOrderId(id);
        assertEquals(List.of(Stage.RECEIVE, Stage.PARSE, Stage.VALIDATE, Stage.SAVE, Stage.SAVE),
                h.stream().map(HistoryEntry::stage).toList());
        assertTrue(h.stream().noneMatch(e -> "U1/I2".equals(e.sourceKey())));
        assertEquals(HistoryResult.SUCCESS, h.get(h.size() - 1).result());
    }

    @Test
    void failedRowIsIdentifiedAndAllRowsRollBack() {
        int before = orderCount();
        orderDb.execute("ALTER TABLE ORDER_TB ADD CONSTRAINT CK_TEST CHECK (ITEM_ID <> 'BAD')");
        try {
            assertThrows(OrderRowException.class,
                    () -> receiver.receive(trace, xml("OK1", "BAD", "OK2"), false));
        } finally {
            orderDb.execute("ALTER TABLE ORDER_TB DROP CONSTRAINT CK_TEST");
        }
        assertEquals(before, orderCount());
        assertEquals(HistoryResult.FAIL, saves("U1/BAD").get(0).result());
        assertTrue(saves("U1/BAD").get(0).message().contains("CK_TEST"));
        assertTrue(saves("U1/OK1").get(0).message().contains("U1/BAD 오류로 함께 롤백"));
    }

    @Test
    void connectionFailureIsRecorded() {
        doThrow(new CannotCreateTransactionException("down")).when(service).save(any());
        assertThrows(RuntimeException.class, () -> receiver.receive(trace, xml("I1"), false));
        assertEquals(HistoryResult.FAIL, saves("U1/I1").get(0).result());
        assertTrue(saves("U1/I1").get(0).message().contains("DB 접속 실패"));
    }

    @Test
    void commitFailureIsUnknownNotFail() {
        doThrow(new TransactionSystemException("commit")).when(service).save(any());
        assertThrows(RuntimeException.class, () -> receiver.receive(trace, xml("I1"), false));
        assertEquals(HistoryResult.UNKNOWN, saves("U1/I1").get(0).result());
    }

    @Test
    void brokenXmlIsRecordedAtParseStage() {
        assertThrows(IllegalArgumentException.class, () -> receiver.receive(trace, "<HEADER>", false));
        HistoryEntry last = history.search(trace, null, HistoryResult.FAIL, 10).get(0);
        assertEquals(Stage.PARSE, last.stage());
    }

    @Test
    void dryRunSavesNothing() {
        int before = orderCount();
        receiver.receive(trace, xml("I1"), true);
        assertEquals(before, orderCount());
        assertTrue(saves("U1/I1").isEmpty());
    }

    @Test
    void invalidOrdersAreStoredWithReason() {
        String items = xml("I1") + "<ITEM><USER_ID>U9</USER_ID><ITEM_ID>I9</ITEM_ID>"
                + "<ITEM_NAME>책</ITEM_NAME><PRICE>2</PRICE></ITEM>";
        var r = receiver.receive(trace, items, false);
        assertEquals(1, r.orderIds().size());
        String id = r.rejected().get(0).orderId();
        var row = orderDb.queryForMap("SELECT * FROM ORDER_TB WHERE ORDER_ID = ?", id);
        assertEquals("FAIL: NO HEADER", row.get("STATUS"));
        assertEquals("I9", row.get("ITEM_ID"));
        assertNull(row.get("ADDRESS"));
        List<HistoryEntry> h = history.findByOrderId(id);
        assertEquals(Stage.VALIDATE, h.get(h.size() - 1).stage());
        assertEquals(HistoryResult.FAIL, h.get(h.size() - 1).result());
    }
}
