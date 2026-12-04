package com.example.tradeorder.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/audit")
public class AuditController {
    private final AuditLogRepository repository;
    public AuditController(AuditLogRepository repository) { this.repository=repository; }
    @GetMapping public Page<AuditLog> list(@RequestParam(required=false) String entityType,
                                           @RequestParam(required=false) String entityId,
                                           @RequestParam(required=false) String correlationId,
                                           @RequestParam(defaultValue="0") int page) {
        if (page < 0) throw new IllegalArgumentException("page must be zero or greater");
        var pageable=PageRequest.of(page, 50, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (entityType != null && entityId != null) return repository.findByEntityTypeAndEntityId(entityType, entityId, pageable);
        if (correlationId != null) return repository.findByCorrelationId(correlationId, pageable);
        return repository.findAll(pageable);
    }
}
