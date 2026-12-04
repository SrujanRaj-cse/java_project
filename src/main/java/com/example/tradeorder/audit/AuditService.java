package com.example.tradeorder.audit;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Instant;
import org.springframework.security.core.context.SecurityContextHolder;

@Service
public class AuditService {
    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(String entityType, Long entityId, String action, String beforeState, String afterState) {
        Long actor = null;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
            try { actor = Long.valueOf(jwt.getSubject()); } catch (NumberFormatException ignored) { }
        }
        repository.save(new AuditLog(actor, entityType, entityId.toString(), action, beforeState, afterState,
                MDC.get("correlationId"), Instant.now()));
    }
}
