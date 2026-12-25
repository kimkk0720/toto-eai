package com.toto.eai.order;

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

/** IF-01 흐름: 수신 → 파싱 → 검증 → 저장. 각 단계의 결과를 이력에 남긴다 */
@Service
public class OrderReceiver {
    public record Outcome(int parsed, List<String> orderIds,
                          List<OrderXmlParser.Rejection> rejected) {}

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
        OrderXmlParser.Result parsed = parse(traceId, xml);
        List<OrderLine> lines = parsed.lines();
        List<String> ids = dryRun || lines.isEmpty() ? List.of() : save(traceId, lines);
        log.info("[{}] parsed={} saved={} rejected={}", traceId, lines.size(), ids.size(),
                parsed.rejected().size());
        return new Outcome(lines.size(), ids, parsed.rejected());
    }

    private OrderXmlParser.Result parse(String traceId, String xml) {
        OrderXmlParser.Result r;
        try {
            r = parser.parse(xml);
        } catch (IllegalArgumentException e) {
            request(traceId, Stage.PARSE, HistoryResult.FAIL, e.getMessage());
            throw e;
        }
        List<HistoryEntry> entries = new ArrayList<>();
        entries.add(HistoryEntry.of(traceId, null, null, Stage.PARSE, HistoryResult.SUCCESS,
                "정상 " + r.lines().size() + "건, 제외 " + r.rejected().size() + "건"));
        r.lines().forEach(l -> entries.add(HistoryEntry.of(traceId, null, l.sourceKey(),
                Stage.VALIDATE, HistoryResult.SUCCESS, null)));
        r.rejected().forEach(x -> entries.add(HistoryEntry.of(traceId, null, x.sourceKey(),
                Stage.VALIDATE, HistoryResult.FAIL, x.reason())));
        history.record(entries);
        return r;
    }

    private List<String> save(String traceId, List<OrderLine> lines) {
        // 이 기록 뒤에 결과가 없으면 저장 도중 앱이 중단된 것
        request(traceId, Stage.SAVE, HistoryResult.START, lines.size() + "건 저장 시작");
        try {
            List<String> ids = service.save(lines);
            List<HistoryEntry> entries = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                entries.add(HistoryEntry.of(traceId, ids.get(i), lines.get(i).sourceKey(),
                        Stage.SAVE, HistoryResult.SUCCESS, "ORDER_TB 저장"));
            }
            history.record(entries);
            return ids;
        } catch (RuntimeException e) {
            recordSaveFailure(traceId, lines, e);
            throw e;
        }
    }

    private void recordSaveFailure(String traceId, List<OrderLine> lines, RuntimeException e) {
        int failedIndex = e instanceof OrderRowException row ? row.index() : -1;
        // 커밋 응답만 못 받은 경우 실제로는 저장됐을 수 있다
        boolean unknown = e instanceof TransactionException
                && !(e instanceof CannotCreateTransactionException);
        String cause = e instanceof CannotCreateTransactionException
                ? "DB 접속 실패 (서버 로그 확인)" : rootMessage(e);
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

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) {
            e = e.getCause();
        }
        return String.valueOf(e.getMessage()).lines().findFirst().orElse(e.getClass().getSimpleName());
    }
}
