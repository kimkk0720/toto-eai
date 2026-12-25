package com.toto.eai.export;

import com.toto.eai.common.DbErrors;
import com.toto.eai.history.HistoryEntry;
import com.toto.eai.history.HistoryRepository;
import com.toto.eai.history.HistoryResult;
import com.toto.eai.history.Stage;
import com.toto.eai.order.OrderRepository;
import com.toto.eai.order.OrderRow;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * IF-02: 요청을 받으면 주문 목록 CSV를 만들어 FTP에 올린다.
 * 어떤 주문을 이미 보냈는지는 이력의 UPLOAD 성공 기록으로 판단한다.
 */
@Service
public class ExportService {
    /** 보낼 주문이 없으면 fileName은 null */
    public record Outcome(String fileName, int count) {}

    private static final Logger log = LoggerFactory.getLogger(ExportService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
    private final OrderRepository orders;
    private final HistoryRepository history;
    private final FtpUploader uploader;
    private final String applicantName;

    public ExportService(OrderRepository orders, HistoryRepository history, FtpUploader uploader,
                         @Value("${app.export.applicant-name}") String applicantName) {
        this.orders = orders;
        this.history = history;
        this.uploader = uploader;
        this.applicantName = applicantName;
    }

    /** synchronized: 동시에 요청해도 같은 주문을 두 파일에 담지 않는다. all이면 보낸 주문도 다시 담는다 */
    public synchronized Outcome export(String traceId, boolean all) {
        List<OrderRow> rows;
        String fileName;
        byte[] content;
        try {
            if (!applicantName.matches("[가-힣]+")) {
                throw new IllegalStateException("지원자 한글 이름(APPLICANT_NAME)이 설정되지 않았습니다");
            }
            Set<String> sent = all ? Set.of() : history.findSucceededOrderIds(Stage.UPLOAD);
            rows = orders.findExportable().stream().filter(r -> !sent.contains(r.orderId())).toList();
            if (rows.isEmpty()) {
                request(traceId, HistoryResult.SUCCESS, "새로 보낼 주문이 없어 파일을 만들지 않음");
                return new Outcome(null, 0);
            }
            fileName = applicantName + "_주문목록_" + LocalDateTime.now().format(TIME) + ".csv";
            content = OrderCsv.write(rows);
        } catch (RuntimeException e) {
            request(traceId, HistoryResult.FAIL, "목록 파일 생성 실패: " + DbErrors.describe(e));
            throw e;
        }
        request(traceId, HistoryResult.SUCCESS,
                fileName + " 생성 (" + rows.size() + "건, " + content.length + "바이트)");

        try {
            uploader.upload(fileName, content);
        } catch (FtpUploadException e) {
            perOrder(traceId, rows, e.uncertain() ? HistoryResult.UNKNOWN : HistoryResult.FAIL,
                    e.getMessage() + " - " + fileName);
            throw e;
        }
        perOrder(traceId, rows, HistoryResult.SUCCESS, "FTP 업로드 - " + fileName);
        log.info("[{}] exported={} bytes={}", traceId, rows.size(), content.length);
        return new Outcome(fileName, rows.size());
    }

    private void request(String traceId, HistoryResult result, String message) {
        history.record(List.of(HistoryEntry.of(traceId, null, null, Stage.EXPORT_FILE, result, message)));
    }

    private void perOrder(String traceId, List<OrderRow> rows, HistoryResult result, String message) {
        history.record(rows.stream().map(r -> HistoryEntry.of(traceId, r.orderId(), r.sourceKey(),
                Stage.UPLOAD, result, message)).toList());
    }
}
