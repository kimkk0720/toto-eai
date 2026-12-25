package com.toto.eai.order;

import java.nio.charset.Charset;
import java.util.List;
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
    private final OrderXmlParser parser;
    private final OrderService service;

    public OrderController(OrderXmlParser parser, OrderService service) {
        this.parser = parser;
        this.service = service;
    }

    @PostMapping("/api/orders")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestBody byte[] body,
            @RequestHeader(value = "Content-Type", required = false) String contentType,
            @RequestParam(defaultValue = "false") boolean dryRun) {
        String traceId = UUID.randomUUID().toString();
        try {
            // charset이 없으면 과제 규격인 EUC-KR(MS949)
            Charset charset = Charset.forName("MS949");
            if (contentType != null && MediaType.parseMediaType(contentType).getCharset() != null) {
                charset = MediaType.parseMediaType(contentType).getCharset();
            }
            OrderXmlParser.Result r = parser.parse(new String(body, charset));
            List<String> ids = dryRun || r.lines().isEmpty() ? List.of() : service.save(r.lines());
            log.info("[{}] parsed={} saved={} noHeader={} noItem={}", traceId, r.lines().size(),
                    ids.size(), r.itemsWithoutHeader(), r.headersWithoutItem());
            return ResponseEntity.ok(Map.of("traceId", traceId, "parsed", r.lines().size(),
                    "orderIds", ids, "itemsWithoutHeader", r.itemsWithoutHeader(),
                    "headersWithoutItem", r.headersWithoutItem()));
        } catch (IllegalArgumentException e) {
            log.warn("[{}] rejected: {}", traceId, e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("traceId", traceId, "error", String.valueOf(e.getMessage())));
        } catch (RuntimeException e) {
            log.error("[{}] save failed", traceId, e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("traceId", traceId, "error", "저장 실패. 서버 로그를 확인하세요"));
        }
    }
}
