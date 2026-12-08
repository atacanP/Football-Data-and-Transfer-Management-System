package com.transfermarkt.model;

import java.math.BigDecimal;

public record PlayerComparisonDto(
        PlayerOverview overview,
        BigDecimal careerTransferFees,
        int injuryCount,
        int totalMinutes,
        int totalYellowCards,
        int totalRedCards,
        BigDecimal gaPer90
) {
}
