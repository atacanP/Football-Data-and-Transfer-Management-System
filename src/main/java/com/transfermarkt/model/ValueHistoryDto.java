package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ValueHistoryDto(
        Long valuationId,
        Long playerId,
        LocalDate valuationDate,
        BigDecimal marketValue
) {
}
