package com.example.tradeorder.audit;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AuditService {
    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(String entityType, Long entityId, String action, String beforeState, String afterState) {
        repository.save(new AuditLog(null, entityType, entityId.toString(), action, beforeState, afterState,
                MDC.get("correlationId"), Instant.now()));
    }
}
