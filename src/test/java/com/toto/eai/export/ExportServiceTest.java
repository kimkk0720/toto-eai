package com.toto.eai.export;

import static org.junit.jupiter.api.Assertions.*;

import com.toto.eai.history.*;
import com.toto.eai.order.OrderRepository;
import com.toto.eai.order.OrderRow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("local")
class ExportServiceTest {
    @TempDir static Path root;
    static LocalFtpServer ftp;

    @DynamicPropertySource
    static void ftp(DynamicPropertyRegistry registry) throws Exception {
        ftp = new LocalFtpServer(0, root);
        registry.add("app.local-ftp.port", ftp::port);
    }

    @Autowired ExportService service;
    @Autowired FtpUploader uploader;
    @Autowired OrderRepository orders;
    @Autowired HistoryRepository history;
    @Autowired JdbcTemplate orderDb;

    @BeforeEach
    void clean() throws IOException {
        orderDb.update("DELETE FROM ORDER_TB");
        ftp.rejectUpload = false;
        ftp.truncateUpload = false;
        for (Path p : files()) {
            Files.delete(p);
        }
    }

    private static List<Path> files() throws IOException {
        try (Stream<Path> s = Files.list(root)) {
            return s.sorted().toList();
        }
    }

    private void order(String id) {
        orderDb.update("INSERT INTO ORDER_TB (ORDER_ID, APPLICANT_KEY, USER_ID, ITEM_ID, NAME, ADDRESS, "
                + "ITEM_NAME, PRICE, STATUS) VALUES (?, 'KKK00036', 'U1', 'I1', '홍', '서울, 중구', '컵', '1', 'SUCCESS')", id);
    }

    private ExportService.Outcome export(boolean all) {
        return service.export(UUID.randomUUID().toString(), all);
    }

    private HistoryEntry last(String id) {
        List<HistoryEntry> h = history.findByOrderId(id);
        return h.get(h.size() - 1);
    }

    @Test
    void uploadsOnlyOrdersNotSentYet() throws IOException {
        order("X001");
        var first = export(false);
        assertTrue(first.fileName().startsWith("테스트지원자_주문목록_"));
        assertEquals("\uFEFF주문번호,고객ID,고객명,주소,상품ID,상품명,금액\r\n"
                + "X001,U1,홍,\"서울, 중구\",I1,컵,1\r\n", Files.readString(root.resolve(first.fileName())));
        assertEquals(HistoryResult.SUCCESS, last("X001").result());

        assertNull(export(false).fileName());
        order("X002");
        assertEquals(1, export(false).count());
        assertEquals(2, export(true).count());
        assertEquals(3, files().size());
    }

    @Test
    void connectionFailureIsRecordedAndSentNextTime() throws Exception {
        order("X010");
        int port = ftp.port();
        ftp.stop();
        try {
            assertThrows(FtpUploadException.class, () -> export(false));
        } finally {
            ftp = new LocalFtpServer(port, root);
        }
        assertEquals(HistoryResult.FAIL, last("X010").result());
        assertTrue(last("X010").message().startsWith("FTP 접속 실패"));
        assertEquals(1, export(false).count());
    }

    @Test
    void rejectedUploadShowsReplyCode() {
        order("X020");
        ftp.rejectUpload = true;
        assertThrows(FtpUploadException.class, () -> export(false));
        assertTrue(last("X020").message().contains("응답 코드 550"));
    }

    @Test
    void truncatedFileIsNotTreatedAsSent() {
        order("X030");
        ftp.truncateUpload = true;
        assertThrows(FtpUploadException.class, () -> export(false));
        assertTrue(last("X030").message().contains("크기 불일치"));
        ftp.truncateUpload = false;
        assertEquals(1, export(false).count());
    }

    @Test
    void existingFileIsNeverOverwritten() throws IOException {
        uploader.upload("같은이름.csv", new byte[] {1});
        assertThrows(FtpUploadException.class, () -> uploader.upload("같은이름.csv", new byte[] {2}));
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(root.resolve("같은이름.csv")));
    }

    @Test
    void refusesWithoutKoreanName() {
        order("X040");
        var s = new ExportService(orders, history, uploader, "");
        assertThrows(IllegalStateException.class, () -> s.export("t-noname", false));
        assertEquals(HistoryResult.FAIL, history.search("t-noname", null, null, 10).get(0).result());
    }

    @Test
    void escapesCsv() {
        String csv = new String(OrderCsv.write(List.of(
                new OrderRow("A000", "U1", "a\"b", null, "I1", "x\ny", "1"))), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.endsWith("A000,U1,\"a\"\"b\",,I1,\"x\ny\",1\r\n"));
    }

    @Test
    void excludesIncompleteOrdersButKeepsShipmentFailures() {
        order("X050");
        orderDb.update("UPDATE ORDER_TB SET STATUS = 'FAIL: NO HEADER'");
        assertEquals(0, export(false).count());
        orderDb.update("UPDATE ORDER_TB SET STATUS = 'FAIL: SHIPMENT ID CONFLICT'");
        assertEquals(1, export(false).count());
    }
}
