package com.transfermarkt.model;

public record LeagueDto(
        Long leagueId,
        String name,
        String country,
        Integer tier,
        String season
) {
}
