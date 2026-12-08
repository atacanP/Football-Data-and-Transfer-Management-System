package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PlayerOverview(
        Long playerId,
        String fullName,
        Integer age,
        LocalDate dateOfBirth,
        String nationality,
        String primaryPosition,
        String preferredFoot,
        BigDecimal currentMarketValue,
        String availabilityStatus,
        Long clubId,
        String clubName,
        Long leagueId,
        String leagueName,
        LocalDate contractEndDate,
        BigDecimal weeklySalary,
        BigDecimal buyoutClause,
        String agentName,
        Integer appearances,
        Integer totalGoals,
        Integer totalAssists,
        BigDecimal avgRating
) {
}
