package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.ClubOption;
import com.transfermarkt.model.DashboardKpis;
import com.transfermarkt.model.NewPlayerForm;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.model.SqlQueryLogEntry;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ScoutingRepository {

    private static final RowMapper<PlayerOverview> PLAYER_OVERVIEW_MAPPER = (rs, rowNum) -> {
        Date contractDate = rs.getDate("contract_end_date");
        return new PlayerOverview(
                rs.getLong("player_id"),
                rs.getString("full_name"),
                rs.getObject("age", Integer.class),
                rs.getString("nationality"),
                rs.getString("primary_position"),
                rs.getString("preferred_foot"),
                rs.getBigDecimal("current_market_value"),
                rs.getString("availability_status"),
                rs.getString("club_name"),
                rs.getString("league_name"),
                contractDate != null ? contractDate.toLocalDate() : null,
                rs.getBigDecimal("weekly_salary")
        );
    };

    private static final RowMapper<ClubOption> CLUB_OPTION_MAPPER = (rs, rowNum) -> new ClubOption(
            rs.getLong("club_id"),
            rs.getString("name"),
            rs.getString("country")
    );

    private static final RowMapper<SqlQueryLogEntry> LOG_ENTRY_MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("execution_timestamp");
        return new SqlQueryLogEntry(
                rs.getLong("log_id"),
                rs.getString("executed_query"),
                ts != null ? ts.toLocalDateTime() : null,
                rs.getString("operation_type"),
                rs.getString("execution_status")
        );
    };

    private final LoggedJdbcExecutor jdbc;

    public ScoutingRepository(LoggedJdbcExecutor jdbc) {
        this.jdbc = jdbc;
    }

    public List<PlayerOverview> findPlayers(String search, String position) {
        StringBuilder sql = new StringBuilder(
                "SELECT player_id, full_name, age, nationality, primary_position, preferred_foot, " +
                "current_market_value, availability_status, club_name, league_name, contract_end_date, weekly_salary " +
                "FROM vw_player_overview WHERE 1=1"
        );
        List<Object> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim() + "%";
            sql.append(" AND (full_name ILIKE ? OR nationality ILIKE ?)");
            params.add(pattern);
            params.add(pattern);
        }

        if (position != null && !position.isBlank()) {
            sql.append(" AND primary_position = ?");
            params.add(position.trim());
        }

        sql.append(" ORDER BY current_market_value DESC NULLS LAST, full_name ASC");
        return jdbc.query(sql.toString(), PLAYER_OVERVIEW_MAPPER, params.toArray());
    }

    public List<String> findDistinctPositions() {
        String sql = "SELECT DISTINCT primary_position FROM vw_player_overview " +
                     "WHERE primary_position IS NOT NULL ORDER BY primary_position ASC";
        return jdbc.query(sql, (rs, rowNum) -> rs.getString("primary_position"));
    }

    public DashboardKpis fetchDashboardKpis() {
        String playerStatsSql = "SELECT COUNT(*) AS total_players, COALESCE(SUM(current_market_value), 0) AS total_value " +
                                "FROM vw_player_overview";
        List<DashboardKpis> stats = jdbc.query(playerStatsSql, (rs, rowNum) -> new DashboardKpis(
                rs.getLong("total_players"),
                rs.getBigDecimal("total_value"),
                0L
        ));

        long totalPlayers = stats.isEmpty() ? 0L : stats.get(0).totalPlayers();
        BigDecimal totalValue = stats.isEmpty() ? BigDecimal.ZERO : stats.get(0).totalMarketValue();

        Long activeClubs = jdbc.queryForObject("SELECT COUNT(*) FROM club", Long.class);
        return new DashboardKpis(totalPlayers, totalValue, activeClubs != null ? activeClubs : 0L);
    }

    public List<ClubOption> findAllClubs() {
        String sql = "SELECT club_id, name, country FROM club ORDER BY name ASC";
        return jdbc.query(sql, CLUB_OPTION_MAPPER);
    }

    public int insertPlayer(NewPlayerForm form) {
        String sql = "INSERT INTO player (first_name, last_name, date_of_birth, nationality, " +
                     "preferred_foot, primary_position, current_market_value, availability_status, club_id) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        Date dob = form.getDateOfBirth() != null ? Date.valueOf(form.getDateOfBirth()) : null;
        return jdbc.update(
                sql,
                form.getFirstName().trim(),
                form.getLastName().trim(),
                dob,
                form.getNationality().trim(),
                form.getPreferredFoot(),
                form.getPrimaryPosition().trim(),
                form.getCurrentMarketValue(),
                form.getAvailabilityStatus(),
                form.getClubId()
        );
    }

    public int updatePlayerValuationAndStatus(Long playerId, BigDecimal currentMarketValue, String availabilityStatus) {
        String sql = "UPDATE player SET current_market_value = ?, availability_status = ? WHERE player_id = ?";
        return jdbc.update(sql, currentMarketValue, availabilityStatus, playerId);
    }

    public List<SqlQueryLogEntry> findLatestLogs(int limit) {
        String sql = "SELECT log_id, executed_query, execution_timestamp, operation_type, execution_status " +
                     "FROM sql_query_log ORDER BY execution_timestamp DESC, log_id DESC LIMIT ?";
        return jdbc.queryUnlogged(sql, LOG_ENTRY_MAPPER, limit);
    }
}
