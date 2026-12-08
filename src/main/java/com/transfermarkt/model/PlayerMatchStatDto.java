package com.transfermarkt.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PlayerMatchStatDto(
        Long statId,
        Long matchId,
        Long playerId,
        String playerName,
        Long clubId,
        String clubName,
        LocalDateTime matchDate,
        String opponentName,
        String scoreline,
        Integer minutesPlayed,
        Integer goals,
        Integer assists,
        Integer yellowCards,
        Integer redCards,
        BigDecimal rating
) {
}
