package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.MatchDto;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.PlayerMatchStatDto;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
public class MatchStatRepository {

    private static final RowMapper<MatchDto> MATCH_MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("match_date");
        return new MatchDto(
                rs.getLong("match_id"),
                rs.getLong("league_id"),
                rs.getString("league_name"),
                rs.getLong("home_club_id"),
                rs.getString("home_club_name"),
                rs.getLong("away_club_id"),
                rs.getString("away_club_name"),
                ts != null ? ts.toLocalDateTime() : null,
                rs.getObject("home_score", Integer.class),
                rs.getObject("away_score", Integer.class),
                rs.getString("stadium")
        );
    };

    private static final RowMapper<PlayerMatchStatDto> STAT_MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("match_date");
        return new PlayerMatchStatDto(
                rs.getLong("stat_id"),
                rs.getLong("match_id"),
                rs.getLong("player_id"),
                rs.getString("player_name"),
                rs.getObject("club_id") instanceof Number n ? n.longValue() : null,
                rs.getString("club_name"),
                ts != null ? ts.toLocalDateTime() : null,
                rs.getString("opponent_name"),
                rs.getString("scoreline"),
                rs.getInt("minutes_played"),
                rs.getInt("goals"),
                rs.getInt("assists"),
                rs.getInt("yellow_cards"),
                rs.getInt("red_cards"),
                rs.getBigDecimal("rating")
        );
    };

    private static final String BASE_MATCH_SELECT =
            "SELECT m.match_id, m.league_id, l.name AS league_name, " +
            "m.home_club_id, hc.name AS home_club_name, " +
            "m.away_club_id, ac.name AS away_club_name, " +
            "m.match_date, m.home_score, m.away_score, m.stadium " +
            "FROM match m " +
            "JOIN league l ON m.league_id = l.league_id " +
            "JOIN club hc ON m.home_club_id = hc.club_id " +
            "JOIN club ac ON m.away_club_id = ac.club_id ";

    private final LoggedJdbcExecutor jdbc;

    public MatchStatRepository(LoggedJdbcExecutor jdbc) {
        this.jdbc = jdbc;
    }

    public List<MatchDto> findMatches(Long leagueId, Long clubId) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendMatchFilters(whereSql, params, leagueId, clubId);
        String sql = BASE_MATCH_SELECT + whereSql + " ORDER BY m.match_date DESC, m.match_id DESC";
        return jdbc.query(sql, MATCH_MAPPER, params.toArray());
    }

    public PageResult<MatchDto> findMatchesPage(
            Long leagueId,
            Long clubId,
            int requestedPage,
            int pageSize
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendMatchFilters(whereSql, params, leagueId, clubId);

        String countSql = "SELECT COUNT(*) FROM match m " + whereSql;
        Long totalObj = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalItems = totalObj != null ? totalObj : 0L;

        int totalPages = PageResult.computeTotalPages(totalItems, pageSize);
        int page = PageResult.clampPage(requestedPage, totalPages);
        int offset = (page - 1) * pageSize;

        String dataSql = BASE_MATCH_SELECT + whereSql +
                " ORDER BY m.match_date DESC, m.match_id DESC LIMIT ? OFFSET ?";
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(pageSize);
        dataParams.add(offset);

        List<MatchDto> items = totalItems == 0
                ? List.of()
                : jdbc.query(dataSql, MATCH_MAPPER, dataParams.toArray());

        return new PageResult<>(items, page, pageSize, totalItems, totalPages);
    }

    private void appendMatchFilters(StringBuilder whereSql, List<Object> params, Long leagueId, Long clubId) {
        if (leagueId != null) {
            whereSql.append(" AND m.league_id = ?");
            params.add(leagueId);
        }
        if (clubId != null) {
            whereSql.append(" AND (m.home_club_id = ? OR m.away_club_id = ?)");
            params.add(clubId);
            params.add(clubId);
        }
    }

    public List<MatchDto> findRecentMatchesByClub(Long clubId, int limit) {
        String sql = BASE_MATCH_SELECT + "WHERE (m.home_club_id = ? OR m.away_club_id = ?) ORDER BY m.match_date DESC LIMIT ?";
        return jdbc.query(sql, MATCH_MAPPER, clubId, clubId, limit);
    }

    public MatchDto findMatchById(Long matchId) {
        String sql = BASE_MATCH_SELECT + "WHERE m.match_id = ?";
        List<MatchDto> list = jdbc.query(sql, MATCH_MAPPER, matchId);
        return list.isEmpty() ? null : list.get(0);
    }

    public int insertMatch(
            Long leagueId,
            Long homeClubId,
            Long awayClubId,
            LocalDateTime matchDate,
            Integer homeScore,
            Integer awayScore,
            String stadium
    ) {
        String sql = "INSERT INTO match (league_id, home_club_id, away_club_id, match_date, home_score, away_score, stadium) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?)";
        return jdbc.update(sql, leagueId, homeClubId, awayClubId, Timestamp.valueOf(matchDate),
                homeScore, awayScore, stadium != null && !stadium.isBlank() ? stadium.trim() : null);
    }

    public int updateMatchScore(Long matchId, Integer homeScore, Integer awayScore) {
        String sql = "UPDATE match SET home_score = ?, away_score = ? WHERE match_id = ?";
        return jdbc.update(sql, homeScore, awayScore, matchId);
    }

    public int deleteMatch(Long matchId) {
        return jdbc.update("DELETE FROM match WHERE match_id = ?", matchId);
    }

    public List<PlayerMatchStatDto> findStatsByPlayer(Long playerId) {
        String sql = "SELECT s.stat_id, s.match_id, s.player_id, (p.first_name || ' ' || p.last_name) AS player_name, " +
                     "p.club_id, COALESCE(pc.name, 'Free Agent') AS club_name, m.match_date, " +
                     "CASE WHEN p.club_id = m.home_club_id THEN ac.name ELSE hc.name END AS opponent_name, " +
                     "CASE WHEN m.home_score IS NOT NULL THEN (m.home_score || ' - ' || m.away_score) ELSE 'TBD' END AS scoreline, " +
                     "s.minutes_played, s.goals, s.assists, s.yellow_cards, s.red_cards, s.rating " +
                     "FROM player_match_stat s " +
                     "JOIN match m ON s.match_id = m.match_id " +
                     "JOIN player p ON s.player_id = p.player_id " +
                     "LEFT JOIN club pc ON p.club_id = pc.club_id " +
                     "JOIN club hc ON m.home_club_id = hc.club_id " +
                     "JOIN club ac ON m.away_club_id = ac.club_id " +
                     "WHERE s.player_id = ? " +
                     "ORDER BY m.match_date DESC, s.stat_id DESC";
        return jdbc.query(sql, STAT_MAPPER, playerId);
    }

    public List<PlayerMatchStatDto> findStatsByMatch(Long matchId) {
        String sql = "SELECT s.stat_id, s.match_id, s.player_id, (p.first_name || ' ' || p.last_name) AS player_name, " +
                     "p.club_id, COALESCE(pc.name, 'Free Agent') AS club_name, m.match_date, " +
                     "(hc.name || ' vs ' || ac.name) AS opponent_name, " +
                     "CASE WHEN m.home_score IS NOT NULL THEN (m.home_score || ' - ' || m.away_score) ELSE 'TBD' END AS scoreline, " +
                     "s.minutes_played, s.goals, s.assists, s.yellow_cards, s.red_cards, s.rating " +
                     "FROM player_match_stat s " +
                     "JOIN match m ON s.match_id = m.match_id " +
                     "JOIN player p ON s.player_id = p.player_id " +
                     "LEFT JOIN club pc ON p.club_id = pc.club_id " +
                     "JOIN club hc ON m.home_club_id = hc.club_id " +
                     "JOIN club ac ON m.away_club_id = ac.club_id " +
                     "WHERE s.match_id = ? " +
                     "ORDER BY s.rating DESC NULLS LAST, s.goals DESC, player_name ASC";
        return jdbc.query(sql, STAT_MAPPER, matchId);
    }

    public int insertPlayerMatchStat(
            Long matchId,
            Long playerId,
            Integer minutesPlayed,
            Integer goals,
            Integer assists,
            Integer yellowCards,
            Integer redCards,
            BigDecimal rating
    ) {
        String sql = "INSERT INTO player_match_stat (match_id, player_id, minutes_played, goals, assists, yellow_cards, red_cards, rating) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        return jdbc.update(sql, matchId, playerId, minutesPlayed, goals, assists, yellowCards, redCards, rating);
    }

    public int deletePlayerMatchStat(Long statId) {
        return jdbc.update("DELETE FROM player_match_stat WHERE stat_id = ?", statId);
    }
}
