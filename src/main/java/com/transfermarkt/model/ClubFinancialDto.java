package com.transfermarkt.model;

import java.math.BigDecimal;

public record ClubFinancialDto(
        Long clubId,
        String clubName,
        String country,
        Integer foundationYear,
        String stadiumName,
        BigDecimal budget,
        Long leagueId,
        String leagueName,
        Integer squadSize,
        BigDecimal totalSquadValue,
        BigDecimal avgPlayerAge,
        BigDecimal weeklyWageBill,
        BigDecimal annualWageBill,
        BigDecimal transferIncome,
        BigDecimal transferSpending,
        BigDecimal netTransferBalance
) {
}
