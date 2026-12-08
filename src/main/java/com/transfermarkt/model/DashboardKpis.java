package com.transfermarkt.model;

import java.math.BigDecimal;

public record DashboardKpis(
        long totalPlayers,
        BigDecimal totalMarketValue,
        BigDecimal totalTransferVolume,
        long activeClubs,
        long totalMatches,
        BigDecimal avgMatchRating
) {
}
