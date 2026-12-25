package com.toto.eai.export;

import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ExportController {
    private static final Logger log = LoggerFactory.getLogger(ExportController.class);
    private final ExportService service;

    public ExportController(ExportService service) {
        this.service = service;
    }

    @PostMapping("/api/exports")
    public ResponseEntity<Map<String, Object>> export(@RequestParam(defaultValue = "false") boolean all) {
        String traceId = UUID.randomUUID().toString();
        try {
            ExportService.Outcome r = service.export(traceId, all);
            return ResponseEntity.ok(r.fileName() == null
                    ? Map.of("traceId", traceId, "count", 0, "message", "새로 보낼 주문이 없습니다")
                    : Map.of("traceId", traceId, "count", r.count(), "fileName", r.fileName()));
        } catch (FtpUploadException e) {
            log.error("[{}] upload failed", traceId, e);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("traceId", traceId, "error", e.getMessage()));
        } catch (RuntimeException e) {
            log.error("[{}] export failed", traceId, e);
            return ResponseEntity.internalServerError().body(Map.of("traceId", traceId,
                    "error", "파일 생성 실패. /api/history?traceId=" + traceId + " 에서 사유를 확인하세요"));
        }
    }
}
