package ru.ngueu.servicewatch.dto;

import java.time.Instant;

public record ServiceResponse(
        Long id,
        String name,
        String description,
        String healthUrl,
        int timeoutMillis,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        String currentStatus,
        Instant lastCheckedAt,
        String lastFailureType,
        String lastMessage
) {
}
