package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransferDto(
        Long transferId,
        Long playerId,
        String playerName,
        Long fromClubId,
        String fromClubName,
        Long toClubId,
        String toClubName,
        BigDecimal transferFee,
        LocalDate transferDate,
        String contractType
) {
}
