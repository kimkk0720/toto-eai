package com.toto.eai.shipment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.toto.eai.history.*;
import com.toto.eai.order.OrderRepository;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
@ActiveProfiles("local")
class ShipmentServiceTest {
    @Autowired ShipmentService service;
    @Autowired HistoryRepository history;
    @Autowired JdbcTemplate orderDb;
    @MockitoSpyBean ShipmentRepository shipments;
    @MockitoSpyBean OrderRepository orders;
    private JdbcTemplate shipmentDb;

    @Autowired
    void shipmentDb(@Qualifier("shipmentDataSource") DataSource ds) {
        shipmentDb = new JdbcTemplate(ds);
    }

    @BeforeEach
    void clean() {
        orderDb.update("DELETE FROM ORDER_TB");
        shipmentDb.update("DELETE FROM SHIPMENT_TB");
    }

    private void order(String id, String address) {
        orderDb.update("INSERT INTO ORDER_TB (ORDER_ID, APPLICANT_KEY, USER_ID, ITEM_ID, NAME, ADDRESS, "
                + "ITEM_NAME, PRICE, STATUS) VALUES (?, 'KKK00036', 'U1', 'I1', '홍', ?, '컵', '1', 'SUCCESS')",
                id, address);
    }

    private String status(String id) {
        return orderDb.queryForObject("SELECT STATUS FROM ORDER_TB WHERE ORDER_ID = ?", String.class, id);
    }

    private int shipmentCount() {
        return shipmentDb.queryForObject("SELECT COUNT(*) FROM SHIPMENT_TB", Integer.class);
    }

    private HistoryEntry last(String id, Stage stage) {
        return history.findByOrderId(id).stream().filter(e -> e.stage() == stage)
                .reduce((a, b) -> b).orElseThrow();
    }

    @Test
    void sendsOnceAndMarksDone() {
        order("S001", "서울");
        assertEquals(1, service.sendPending().sent());
        assertEquals(0, service.sendPending().pending());
        assertEquals("SHIPPED", status("S001"));
        assertEquals(new Shipment("S001", "S001", "I1", "서울"), shipments.find("S001").orElseThrow());
        assertEquals("STATUS SUCCESS → SHIPPED", last("S001", Stage.STATUS_UPDATE).message());
    }

    @Test
    void badOrderDoesNotBlockOthers() {
        order("S010", null);
        order("S011", "서울");
        var r = service.sendPending();
        assertEquals(1, r.sent());
        assertEquals(1, r.errors());
        assertEquals("FAIL: SHIPMENT NO ADDRESS", status("S010"));
        assertEquals("NO ADDRESS", last("S010", Stage.SHIP).message());
        assertEquals("SHIPPED", status("S011"));
    }

    @Test
    void statusUpdateFailureIsRecoveredWithoutDuplicate() {
        order("S020", "서울");
        doThrow(new CannotAcquireLockException("lock")).doCallRealMethod()
                .when(orders).changeStatus(any(), any());
        service.sendPending();
        assertEquals("SUCCESS", status("S020"));
        assertEquals(HistoryResult.FAIL, last("S020", Stage.STATUS_UPDATE).result());

        service.sendPending();
        assertEquals("SHIPPED", status("S020"));
        assertEquals(1, shipmentCount());
        assertEquals("이미 전송된 건 확인", last("S020", Stage.SHIP).message());
    }

    @Test
    void differentExistingShipmentIsAnError() {
        order("S030", "서울");
        shipments.insert(new Shipment("S030", "S030", "I1", "부산"));
        service.sendPending();
        assertEquals("FAIL: SHIPMENT ID CONFLICT", status("S030"));
        assertEquals("부산", shipments.find("S030").orElseThrow().address());
    }

    @Test
    void givesUpAfterFiveRetries() {
        order("S040", "서울");
        doThrow(new CannotAcquireLockException("lock")).when(shipments).insert(any());
        for (int i = 0; i < 5; i++) {
            service.sendPending();
            assertEquals("SUCCESS", status("S040"));
        }
        service.sendPending();
        assertEquals("FAIL: SHIPMENT RETRY EXCEEDED", status("S040"));
        assertTrue(last("S040", Stage.SHIP).message().contains("재시도 5회 초과"));
    }

    @Test
    void connectionFailureStopsRunAndIsNotCountedAsRetry() {
        order("S050", "서울");
        order("S051", "서울");
        doThrow(new DataAccessResourceFailureException("host secret")).when(shipments).find(any());
        for (int i = 0; i < 7; i++) {
            assertTrue(service.sendPending().aborted());
        }
        assertEquals(List.of("SUCCESS", "SUCCESS"), List.of(status("S050"), status("S051")));
        assertEquals(0, history.countFailures("S050", Stage.SHIP));
        verify(shipments, never()).find("S051");
        assertFalse(last("S050", Stage.SHIP).message().contains("host secret"));

        reset(shipments);
        assertEquals(2, service.sendPending().sent());
    }

    @Test
    void ordersFailedAtReceiptAreNeverSent() {
        order("S060", "서울");
        orderDb.update("UPDATE ORDER_TB SET STATUS = 'FAIL: NO HEADER'");
        assertEquals(0, service.sendPending().pending());
        assertEquals(0, shipmentCount());
    }
}
