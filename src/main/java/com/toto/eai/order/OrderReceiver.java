package com.toto.eai.order;

import com.toto.eai.common.DbErrors;
import com.toto.eai.history.HistoryEntry;
import com.toto.eai.history.HistoryRepository;
import com.toto.eai.history.HistoryResult;
import com.toto.eai.history.Stage;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionException;

/** IF-01 흐름: 수신 → 파싱 → 검증 → 저장. 오류 주문도 사유와 함께 저장하고, 각 단계의 결과를 이력에 남긴다 */
@Service
public class OrderReceiver {
    /** dryRun이면 orderId는 null */
    public record Rejection(String orderId, String sourceKey, String reason) {}

    /** orderIds는 정상 주문만 담는다 */
    public record Outcome(int parsed, List<String> orderIds, List<Rejection> rejected) {}

    private static final Logger log = LoggerFactory.getLogger(OrderReceiver.class);
    private final OrderXmlParser parser;
    private final OrderService service;
    private final HistoryRepository history;

    public OrderReceiver(OrderXmlParser parser, OrderService service, HistoryRepository history) {
        this.parser = parser;
        this.service = service;
        this.history = history;
    }

    public Outcome receive(String traceId, String xml, boolean dryRun) {
        request(traceId, Stage.RECEIVE, HistoryResult.SUCCESS,
                xml.length() + "자 수신" + (dryRun ? " (dryRun: 저장 안 함)" : ""));
        List<OrderLine> lines = parse(traceId, xml);
        List<String> ids = null;
        if (dryRun) {
            history.record(invalidEntries(traceId, lines, null));
        } else {
            ids = save(traceId, lines);
        }

        List<String> validIds = new ArrayList<>();
        List<Rejection> rejected = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            OrderLine line = lines.get(i);
            String id = ids == null ? null : ids.get(i);
            if (!line.valid()) {
                rejected.add(new Rejection(id, line.sourceKey(), line.failReason()));
            } else if (id != null) {
                validIds.add(id);
            }
        }
        int valid = lines.size() - rejected.size();
        log.info("[{}] valid={} rejected={} dryRun={}", traceId, valid, rejected.size(), dryRun);
        return new Outcome(valid, validIds, rejected);
    }

    private List<OrderLine> parse(String traceId, String xml) {
        List<OrderLine> lines;
        try {
            lines = parser.parse(xml);
        } catch (IllegalArgumentException e) {
            request(traceId, Stage.PARSE, HistoryResult.FAIL, e.getMessage());
            throw e;
        }
        long valid = lines.stream().filter(OrderLine::valid).count();
        request(traceId, Stage.PARSE, HistoryResult.SUCCESS,
                "정상 " + valid + "건, 오류 " + (lines.size() - valid) + "건");
        history.record(lines.stream().filter(OrderLine::valid).map(l -> HistoryEntry.of(traceId, null,
                l.sourceKey(), Stage.VALIDATE, HistoryResult.SUCCESS, null)).toList());
        return lines;
    }

    private List<String> save(String traceId, List<OrderLine> lines) {
        // 이 기록 뒤에 결과가 없으면 저장 도중 앱이 중단된 것
        request(traceId, Stage.SAVE, HistoryResult.START, lines.size() + "건 저장 시작");
        try {
            List<String> ids = service.save(lines);
            List<HistoryEntry> entries = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).valid()) {
                    entries.add(HistoryEntry.of(traceId, ids.get(i), lines.get(i).sourceKey(),
                            Stage.SAVE, HistoryResult.SUCCESS, "ORDER_TB 저장"));
                }
            }
            entries.addAll(invalidEntries(traceId, lines, ids));
            history.record(entries);
            return ids;
        } catch (RuntimeException e) {
            history.record(invalidEntries(traceId, lines, null));
            recordSaveFailure(traceId, lines, e);
            throw e;
        }
    }

    /** 오류 주문이 멈춘 단계는 VALIDATE이므로, 저장된 주문번호와 함께 한 번만 기록한다 */
    private static List<HistoryEntry> invalidEntries(String traceId, List<OrderLine> lines, List<String> ids) {
        List<HistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            OrderLine l = lines.get(i);
            if (!l.valid()) {
                entries.add(HistoryEntry.of(traceId, ids == null ? null : ids.get(i), l.sourceKey(),
                        Stage.VALIDATE, HistoryResult.FAIL,
                        l.failReason() + (ids == null ? "" : " (ORDER_TB에 오류 주문으로 저장)")));
            }
        }
        return entries;
    }

    private void recordSaveFailure(String traceId, List<OrderLine> lines, RuntimeException e) {
        int failedIndex = e instanceof OrderRowException row ? row.index() : -1;
        // 커밋 응답만 못 받은 경우 실제로는 저장됐을 수 있다
        boolean unknown = e instanceof TransactionException
                && !(e instanceof CannotCreateTransactionException);
        String cause = e instanceof CannotCreateTransactionException
                ? "DB 접속 실패 (서버 로그 확인)" : DbErrors.rootMessage(e);
        List<HistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String message;
            if (unknown) {
                message = "커밋 결과 불확실, ORDER_TB 확인 필요: " + cause;
            } else if (failedIndex >= 0 && i != failedIndex) {
                message = "같은 요청의 " + lines.get(failedIndex).sourceKey() + " 오류로 함께 롤백";
            } else {
                message = cause;
            }
            entries.add(HistoryEntry.of(traceId, null, lines.get(i).sourceKey(), Stage.SAVE,
                    unknown ? HistoryResult.UNKNOWN : HistoryResult.FAIL, message));
        }
        history.record(entries);
    }

    private void request(String traceId, Stage stage, HistoryResult result, String message) {
        history.record(List.of(HistoryEntry.of(traceId, null, null, stage, result, message)));
    }
}
