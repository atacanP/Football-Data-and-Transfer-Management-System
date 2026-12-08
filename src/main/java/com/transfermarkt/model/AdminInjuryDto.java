package com.transfermarkt.model;

import java.time.LocalDate;

public record AdminInjuryDto(
        Long injuryId,
        Long playerId,
        String playerName,
        String clubName,
        String injuryType,
        LocalDate startDate,
        LocalDate expectedReturnDate
) {
}
