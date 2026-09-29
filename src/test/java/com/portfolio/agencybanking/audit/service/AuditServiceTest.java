package com.portfolio.agencybanking.audit.service;

import com.portfolio.agencybanking.audit.entity.AuditLog;
import com.portfolio.agencybanking.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditService = new AuditService(auditLogRepository);
    }

    @Test
    void recordSavesAuditLogCorrectly() {
        UUID userId = UUID.randomUUID();
        String metadata = "{\"role\":\"CUSTOMER\"}";

        auditService.record(userId, "USER_REGISTERED", "USER", userId.toString(), metadata);

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditLogCaptor.capture());
        AuditLog savedAuditLog = auditLogCaptor.getValue();

        assertThat(savedAuditLog.getUserId()).isEqualTo(userId);
        assertThat(savedAuditLog.getAction()).isEqualTo("USER_REGISTERED");
        assertThat(savedAuditLog.getResourceType()).isEqualTo("USER");
        assertThat(savedAuditLog.getResourceId()).isEqualTo(userId.toString());
        assertThat(savedAuditLog.getMetadata()).isEqualTo(metadata);
    }

    @Test
    void recordDoesNotStoreSensitiveMetadataValues() {
        UUID userId = UUID.randomUUID();

        auditService.record(
                userId,
                "USER_LOGIN",
                "USER",
                userId.toString(),
                "{\"password\":\"secret\",\"jwt\":\"token-value\",\"pin\":\"1234\"}"
        );

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditLogCaptor.capture());

        assertThat(auditLogCaptor.getValue().getMetadata()).isEqualTo("[REDACTED_SENSITIVE_METADATA]");
        assertThat(auditLogCaptor.getValue().getMetadata()).doesNotContain("secret", "token-value", "1234");
    }

    @Test
    void findByUserIdReturnsUserAuditLogs() {
        UUID userId = UUID.randomUUID();
        AuditLog auditLog = auditLog(userId, "ACCOUNT_CREATED", "ACCOUNT", UUID.randomUUID().toString());

        when(auditLogRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(auditLog));

        List<AuditLog> auditLogs = auditService.findByUserId(userId);

        assertThat(auditLogs).containsExactly(auditLog);
    }

    @Test
    void findByResourceReturnsResourceAuditLogs() {
        String resourceId = UUID.randomUUID().toString();
        AuditLog auditLog = auditLog(UUID.randomUUID(), "TRANSFER_COMPLETED", "TRANSACTION", resourceId);

        when(auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("TRANSACTION", resourceId))
                .thenReturn(List.of(auditLog));

        List<AuditLog> auditLogs = auditService.findByResource("TRANSACTION", resourceId);

        assertThat(auditLogs).containsExactly(auditLog);
    }

    @Test
    void recordDoesNotThrowWhenRepositoryFails() {
        UUID userId = UUID.randomUUID();
        when(auditLogRepository.save(any(AuditLog.class))).thenThrow(new IllegalStateException("database unavailable"));

        auditService.record(userId, "USER_LOGIN", "USER", userId.toString(), "{}");

        verify(auditLogRepository).save(any(AuditLog.class));
    }

    private AuditLog auditLog(UUID userId, String action, String resourceType, String resourceId) {
        return AuditLog.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .action(action)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .metadata("{}")
                .createdAt(Instant.now())
                .build();
    }
}
