package com.transfermarkt.model;

import java.util.List;

public record GlobalSearchResults(
        List<PlayerOverview> players,
        List<ClubFinancialDto> clubs,
        List<LeagueDto> leagues,
        List<AgentDto> agents
) {
}
