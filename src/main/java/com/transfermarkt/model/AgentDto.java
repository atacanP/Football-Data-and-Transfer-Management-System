package com.transfermarkt.model;

import java.math.BigDecimal;

public record AgentDto(
        Long agentId,
        String name,
        String agencyName,
        String contactEmail,
        Integer playerCount,
        BigDecimal totalPortfolioValue
) {
}
