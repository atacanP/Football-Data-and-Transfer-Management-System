package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PlayerOverview(
        Long playerId,
        String fullName,
        Integer age,
        String nationality,
        String primaryPosition,
        String preferredFoot,
        BigDecimal currentMarketValue,
        String availabilityStatus,
        String clubName,
        String leagueName,
        LocalDate contractEndDate,
        BigDecimal weeklySalary
) {
}
