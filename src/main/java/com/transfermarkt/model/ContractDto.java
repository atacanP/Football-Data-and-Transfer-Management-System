package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContractDto(
        Long contractId,
        Long playerId,
        String playerName,
        Long clubId,
        String clubName,
        Long agentId,
        String agentName,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal weeklySalary,
        BigDecimal buyoutClause,
        String status
) {
}
