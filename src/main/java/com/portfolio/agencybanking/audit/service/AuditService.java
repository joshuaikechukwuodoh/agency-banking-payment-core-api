package com.portfolio.agencybanking.audit.service;

import com.portfolio.agencybanking.audit.entity.AuditLog;
import com.portfolio.agencybanking.audit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuditService {

    private static final int MAX_METADATA_LENGTH = 2_000;
    private static final Pattern SENSITIVE_KEY_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|jwt|pin|cvv|secret|authorization)",
            Pattern.CASE_INSENSITIVE
    );

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public void record(UUID userId, String action, String resourceType, String resourceId, String metadata) {
        try {
            AuditLog auditLog = AuditLog.builder()
                    .userId(userId)
                    .action(requireText(action, "action"))
                    .resourceType(requireText(resourceType, "resourceType"))
                    .resourceId(requireText(resourceId, "resourceId"))
                    .metadata(sanitizeMetadata(metadata))
                    .build();

            auditLogRepository.save(auditLog);
        } catch (RuntimeException ignored) {
            // Audit should never corrupt the business action it is observing.
        }
    }

    @Transactional(readOnly = true)
    public List<AuditLog> findByUserId(UUID userId) {
        return auditLogRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> findByResource(String resourceType, String resourceId) {
        return auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc(resourceType, resourceId);
    }

    private String sanitizeMetadata(String metadata) {
        if (!StringUtils.hasText(metadata)) {
            return null;
        }

        String trimmedMetadata = metadata.trim();
        String lowerMetadata = trimmedMetadata.toLowerCase(Locale.ROOT);

        if (SENSITIVE_KEY_PATTERN.matcher(lowerMetadata).find()) {
            return "[REDACTED_SENSITIVE_METADATA]";
        }

        if (trimmedMetadata.length() > MAX_METADATA_LENGTH) {
            return trimmedMetadata.substring(0, MAX_METADATA_LENGTH);
        }

        return trimmedMetadata;
    }

    private String requireText(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }

        return value.trim();
    }
}
