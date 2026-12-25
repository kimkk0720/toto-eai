package com.toto.eai.history;

import java.time.LocalDateTime;

/**
 * sourceKey: ORDER_ID가 채번되기 전에도 주문을 찾기 위한 USER_ID/ITEM_ID.
 * orderId와 sourceKey가 모두 null이면 요청 전체에 대한 기록이다.
 */
public record HistoryEntry(String traceId, String orderId, String sourceKey, Stage stage,
                           HistoryResult result, String message, LocalDateTime createdAt) {
    public static HistoryEntry of(String traceId, String orderId, String sourceKey, Stage stage,
                                  HistoryResult result, String message) {
        return new HistoryEntry(traceId, orderId, sourceKey, stage, result, message,
                LocalDateTime.now());
    }
}
