package com.transfermarkt.model;

import java.time.LocalDate;

public record InjuryHistoryDto(
        Long injuryId,
        Long playerId,
        String injuryType,
        LocalDate startDate,
        LocalDate expectedReturnDate
) {
}
