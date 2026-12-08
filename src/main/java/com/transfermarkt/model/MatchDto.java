package com.transfermarkt.model;

import java.time.LocalDateTime;

public record MatchDto(
        Long matchId,
        Long leagueId,
        String leagueName,
        Long homeClubId,
        String homeClubName,
        Long awayClubId,
        String awayClubName,
        LocalDateTime matchDate,
        Integer homeScore,
        Integer awayScore,
        String stadium
) {
}
