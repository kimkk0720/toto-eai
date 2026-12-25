package com.toto.eai.history;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class HistoryController {
    public record OrderHistory(String orderId, Stage lastStage, HistoryResult lastResult,
                               String lastMessage, List<HistoryEntry> history) {}

    private final HistoryRepository repository;

    public HistoryController(HistoryRepository repository) {
        this.repository = repository;
    }

    /** 이 주문이 어디까지 처리됐는지 */
    @GetMapping("/api/orders/{orderId}/history")
    public ResponseEntity<OrderHistory> byOrder(@PathVariable String orderId) {
        List<HistoryEntry> list = repository.findByOrderId(orderId);
        if (list.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        // 요청 전체 기록이 아닌 이 주문의 마지막 기록
        HistoryEntry last = list.stream().filter(e -> orderId.equals(e.orderId()))
                .reduce((a, b) -> b).orElseThrow();
        return ResponseEntity.ok(new OrderHistory(orderId, last.stage(), last.result(),
                last.message(), list));
    }

    /** 주문번호가 없는 실패 건은 traceId, sourceKey(USER_ID/ITEM_ID), result로 찾는다. 최신순 */
    @GetMapping("/api/history")
    public List<HistoryEntry> search(@RequestParam(required = false) String traceId,
                                     @RequestParam(required = false) String sourceKey,
                                     @RequestParam(required = false) HistoryResult result,
                                     @RequestParam(defaultValue = "200") int limit) {
        return repository.search(traceId, sourceKey, result, limit);
    }
}
