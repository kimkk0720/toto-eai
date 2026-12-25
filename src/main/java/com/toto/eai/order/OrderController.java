package com.toto.eai.order;

import java.nio.charset.Charset;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class OrderController {
    private static final Logger log = LoggerFactory.getLogger(OrderController.class);
    private final OrderReceiver receiver;

    public OrderController(OrderReceiver receiver) {
        this.receiver = receiver;
    }

    @PostMapping("/api/orders")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestBody(required = false) byte[] body,
            @RequestHeader(value = "Content-Type", required = false) String contentType,
            @RequestParam(defaultValue = "false") boolean dryRun) {
        String traceId = UUID.randomUUID().toString();
        try {
            // charset이 없으면 과제 규격인 EUC-KR(MS949)
            Charset charset = Charset.forName("MS949");
            if (contentType != null && MediaType.parseMediaType(contentType).getCharset() != null) {
                charset = MediaType.parseMediaType(contentType).getCharset();
            }
            String xml = body == null ? "" : new String(body, charset);
            OrderReceiver.Outcome r = receiver.receive(traceId, xml, dryRun);
            return ResponseEntity.ok(Map.of("traceId", traceId, "parsed", r.parsed(),
                    "orderIds", r.orderIds(), "rejected", r.rejected()));
        } catch (IllegalArgumentException e) {
            log.warn("[{}] rejected: {}", traceId, e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("traceId", traceId, "error", String.valueOf(e.getMessage())));
        } catch (RuntimeException e) {
            log.error("[{}] save failed", traceId, e);
            return ResponseEntity.internalServerError().body(Map.of("traceId", traceId,
                    "error", "저장 실패. /api/history?traceId=" + traceId + " 에서 사유를 확인하세요"));
        }
    }
}
