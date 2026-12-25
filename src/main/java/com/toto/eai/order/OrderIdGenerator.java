package com.toto.eai.order;

import java.util.ArrayList;
import java.util.List;

/** A000 ~ Z999 순번. last가 null이면 A000부터 */
public final class OrderIdGenerator {
    private OrderIdGenerator() {}

    public static List<String> next(String last, int count) {
        int seq = last == null ? 0
                : (last.charAt(0) - 'A') * 1000 + Integer.parseInt(last.substring(1)) + 1;
        if (seq + count > 26_000) {
            throw new IllegalStateException("ORDER_ID가 모두 사용되었습니다");
        }
        List<String> ids = new ArrayList<>(count);
        for (int i = seq; i < seq + count; i++) {
            ids.add("%c%03d".formatted((char) ('A' + i / 1000), i % 1000));
        }
        return ids;
    }
}
