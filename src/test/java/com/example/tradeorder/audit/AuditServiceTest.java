package com.example.tradeorder.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AuditServiceTest {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);

    @AfterEach void clearMdc() { MDC.clear(); }

    @Test void recordsStateChangeAndCorrelationId() {
        MDC.put("correlationId", "trace-123");
        AuditService service = new AuditService(repository);
        service.record("ORDER", 25L, "PLACED", null, "{\"status\":\"NEW\"}");
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEntityType()).isEqualTo("ORDER");
        assertThat(captor.getValue().getEntityId()).isEqualTo("25");
        assertThat(captor.getValue().getAction()).isEqualTo("PLACED");
        assertThat(captor.getValue().getCorrelationId()).isEqualTo("trace-123");
    }
}
