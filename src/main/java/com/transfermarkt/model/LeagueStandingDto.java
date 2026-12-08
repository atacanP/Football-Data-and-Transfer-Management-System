package com.transfermarkt.model;

import java.math.BigDecimal;

public record LeagueStandingDto(
        Long leagueId,
        String leagueName,
        Long clubId,
        String clubName,
        Integer played,
        Integer won,
        Integer drawn,
        Integer lost,
        Integer goalsFor,
        Integer goalsAgainst,
        Integer goalDifference,
        Integer points,
        BigDecimal squadMarketValue
) {
}
