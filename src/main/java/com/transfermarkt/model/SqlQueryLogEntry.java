package com.transfermarkt.model;

import java.time.LocalDateTime;

public record SqlQueryLogEntry(
        Long logId,
        String executedQuery,
        LocalDateTime executionTimestamp,
        String operationType,
        String executionStatus
) {
}
