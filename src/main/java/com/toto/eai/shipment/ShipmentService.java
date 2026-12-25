package com.toto.eai.shipment;

import com.toto.eai.common.DbErrors;
import com.toto.eai.history.HistoryEntry;
import com.toto.eai.history.HistoryRepository;
import com.toto.eai.history.HistoryResult;
import com.toto.eai.history.Stage;
import com.toto.eai.order.OrderRepository;
import com.toto.eai.order.OrderStatus;
import com.toto.eai.order.PendingOrder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * IF-03: SUCCESS인 주문만 한 건씩 SHIPMENT_TB에 넣고 STATUS를 SHIPPED로 바꾼다.
 * 두 DB를 한 트랜잭션으로 묶을 수 없으므로, INSERT 뒤 상태 변경에 실패하면
 * 다음 주기에 이미 들어간 건을 확인하고 상태만 바꾼다(중복 전송 방지).
 */
@Service
public class ShipmentService {
    public record Summary(String traceId, int pending, int sent, int errors, boolean aborted) {}

    private static final Logger log = LoggerFactory.getLogger(ShipmentService.class);
    private final OrderRepository orders;
    private final ShipmentRepository shipments;
    private final HistoryRepository history;
    private final int maxRetries;

    public ShipmentService(OrderRepository orders, ShipmentRepository shipments,
                           HistoryRepository history,
                           @Value("${app.shipment.max-retries}") int maxRetries) {
        this.orders = orders;
        this.shipments = shipments;
        this.history = history;
        this.maxRetries = maxRetries;
    }

    public Summary sendPending() {
        String traceId = UUID.randomUUID().toString();
        List<PendingOrder> pending;
        try {
            pending = orders.findPending();
        } catch (RuntimeException e) {
            log.error("[{}] 대기 주문 조회 실패", traceId, e);
            record(traceId, null, Stage.SHIP, HistoryResult.FAIL, "대기 주문 조회 실패: " + DbErrors.describe(e));
            return new Summary(traceId, 0, 0, 0, true);
        }
        int sent = 0;
        int errors = 0;
        for (PendingOrder order : pending) {
            try {
                if (send(traceId, order)) {
                    sent++;
                } else {
                    errors++;
                }
            } catch (RuntimeException e) {
                // 접속 장애는 주문 잘못이 아니므로 재시도 횟수에 넣지 않고 다음 주기로 미룬다
                log.error("[{}] {} 처리 중 접속 장애로 중단", traceId, order.orderId(), e);
                record(traceId, null, Stage.SHIP, HistoryResult.FAIL, "DB 접속 장애로 "
                        + order.orderId() + "에서 중단. 남은 주문은 다음 주기에 처리");
                return new Summary(traceId, pending.size(), sent, errors, true);
            }
        }
        if (!pending.isEmpty()) {
            log.info("[{}] shipment pending={} sent={} errors={}", traceId, pending.size(), sent, errors);
        }
        return new Summary(traceId, pending.size(), sent, errors, false);
    }

    /** 접속 장애일 때만 예외를 던진다 */
    private boolean send(String traceId, PendingOrder order) {
        String invalid = validate(order);
        if (invalid != null) {
            return giveUp(traceId, order, invalid, null);
        }
        String message;
        try {
            message = ship(order);
        } catch (RuntimeException e) {
            if (DbErrors.isConnectionProblem(e)) {
                record(traceId, order, Stage.SHIP, HistoryResult.UNKNOWN,
                        "운송 DB 접속 장애. 저장 여부는 다음 주기에 확인");
                throw e;
            }
            if (e instanceof DataIntegrityViolationException && !(e instanceof DuplicateKeyException)) {
                return giveUp(traceId, order, "REJECTED BY DB", DbErrors.describe(e));
            }
            return retryLater(traceId, order, e);
        }
        if (message == null) {
            return giveUp(traceId, order, "ID CONFLICT", "같은 SHIPMENT_ID가 다른 내용으로 이미 있습니다");
        }
        record(traceId, order, Stage.SHIP, HistoryResult.SUCCESS, message);
        return changeStatus(traceId, order, OrderStatus.SHIPPED);
    }

    /** 이력 메시지를 돌려준다. 다른 내용의 배송이 이미 있으면 null */
    private String ship(PendingOrder order) {
        Shipment shipment = new Shipment(order.orderId(), order.orderId(), order.itemId(),
                order.address());
        Optional<Shipment> existing = shipments.find(shipment.shipmentId());
        if (existing.isEmpty()) {
            shipments.insert(shipment);
            return "SHIPMENT_TB 저장";
        }
        return existing.get().equals(shipment) ? "이미 전송된 건 확인" : null;
    }

    private static String validate(PendingOrder o) {
        if (!o.orderId().matches("[A-Z][0-9]{3}")) {
            return "INVALID ORDER_ID";
        }
        if (o.itemId() == null || o.itemId().isBlank()) {
            return "NO ITEM_ID";
        }
        return o.address() == null || o.address().isBlank() ? "NO ADDRESS" : null;
    }

    private boolean retryLater(String traceId, PendingOrder order, RuntimeException e) {
        log.warn("[{}] {} 전송 실패", traceId, order.orderId(), e);
        int failures = history.countFailures(order.orderId(), Stage.SHIP) + 1;
        if (failures > maxRetries) {
            return giveUp(traceId, order, "RETRY EXCEEDED",
                    "재시도 " + maxRetries + "회 초과: " + DbErrors.describe(e));
        }
        record(traceId, order, Stage.SHIP, HistoryResult.FAIL,
                DbErrors.describe(e) + " (실패 " + failures + "회, 다음 주기에 재시도)");
        return false;
    }

    /** STATUS에는 영문 사유(reason)만, 이력에는 상세 내용(detail)까지 남긴다 */
    private boolean giveUp(String traceId, PendingOrder order, String reason, String detail) {
        record(traceId, order, Stage.SHIP, HistoryResult.FAIL,
                detail == null ? reason : reason + " - " + detail);
        changeStatus(traceId, order, OrderStatus.fail("SHIPMENT " + reason));
        return false;
    }

    private boolean changeStatus(String traceId, PendingOrder order, String status) {
        try {
            if (orders.changeStatus(order.orderId(), status)) {
                record(traceId, order, Stage.STATUS_UPDATE, HistoryResult.SUCCESS, "STATUS SUCCESS → " + status);
                return true;
            }
            record(traceId, order, Stage.STATUS_UPDATE, HistoryResult.FAIL,
                    "STATUS가 이미 SUCCESS가 아니어서 바꾸지 않음: " + status);
            return false;
        } catch (RuntimeException e) {
            log.warn("[{}] {} 상태 변경 실패", traceId, order.orderId(), e);
            record(traceId, order, Stage.STATUS_UPDATE, HistoryResult.FAIL,
                    "STATUS " + status + " 변경 실패, 다음 주기에 다시 처리: " + DbErrors.describe(e));
            if (DbErrors.isConnectionProblem(e)) {
                throw e;
            }
            return false;
        }
    }

    private void record(String traceId, PendingOrder order, Stage stage, HistoryResult result,
                        String message) {
        history.record(List.of(HistoryEntry.of(traceId, order == null ? null : order.orderId(),
                order == null ? null : order.sourceKey(), stage, result, message)));
    }
}
