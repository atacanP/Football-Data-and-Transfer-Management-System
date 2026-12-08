package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.AdminInjuryDto;
import com.transfermarkt.model.DashboardKpis;
import com.transfermarkt.model.InjuryHistoryDto;
import com.transfermarkt.model.NewPlayerForm;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.model.ValueHistoryDto;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class ScoutingRepository {

    public static final RowMapper<PlayerOverview> PLAYER_OVERVIEW_MAPPER = (rs, rowNum) -> {
        Date dob = rs.getDate("date_of_birth");
        Date contractDate = rs.getDate("contract_end_date");
        return new PlayerOverview(
                rs.getLong("player_id"),
                rs.getString("full_name"),
                rs.getObject("age", Integer.class),
                dob != null ? dob.toLocalDate() : null,
                rs.getString("nationality"),
                rs.getString("primary_position"),
                rs.getString("preferred_foot"),
                rs.getBigDecimal("current_market_value"),
                rs.getString("availability_status"),
                rs.getObject("club_id") instanceof Number n1 ? n1.longValue() : null,
                rs.getString("club_name"),
                rs.getObject("league_id") instanceof Number n2 ? n2.longValue() : null,
                rs.getString("league_name"),
                contractDate != null ? contractDate.toLocalDate() : null,
                rs.getBigDecimal("weekly_salary"),
                rs.getBigDecimal("buyout_clause"),
                rs.getString("agent_name"),
                rs.getObject("appearances", Integer.class),
                rs.getObject("total_goals", Integer.class),
                rs.getObject("total_assists", Integer.class),
                rs.getBigDecimal("avg_rating")
        );
    };

    private static final String BASE_PLAYER_SELECT =
            "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
            "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
            "contract_end_date, weekly_salary, buyout_clause, agent_name, " +
            "appearances, total_goals, total_assists, avg_rating " +
            "FROM vw_player_overview ";

    private static final Map<String, String> SORT_COLUMN_MAP = Map.of(
            "value", "current_market_value",
            "age", "age",
            "goals", "total_goals",
            "assists", "total_assists",
            "rating", "avg_rating",
            "salary", "weekly_salary",
            "contract", "contract_end_date",
            "name", "full_name"
    );

    private final LoggedJdbcExecutor jdbc;

    public ScoutingRepository(LoggedJdbcExecutor jdbc) {
        this.jdbc = jdbc;
    }

    public List<PlayerOverview> findPlayers(
            String search,
            Long leagueId,
            Long clubId,
            String position,
            String foot,
            String status,
            BigDecimal minValue,
            BigDecimal maxValue,
            Integer maxAge,
            boolean expiringSoon,
            String sortBy,
            String sortDir
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendPlayerFilters(whereSql, params, search, leagueId, clubId, position, foot, status,
                minValue, maxValue, maxAge, expiringSoon);

        String col = SORT_COLUMN_MAP.getOrDefault(sortBy != null ? sortBy : "value", "current_market_value");
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        String sql = BASE_PLAYER_SELECT + whereSql + " ORDER BY " + col + " " + dir + " NULLS LAST, full_name ASC";

        return jdbc.query(sql, PLAYER_OVERVIEW_MAPPER, params.toArray());
    }

    public PageResult<PlayerOverview> findPlayersPage(
            String search,
            Long leagueId,
            Long clubId,
            String position,
            String foot,
            String status,
            BigDecimal minValue,
            BigDecimal maxValue,
            Integer maxAge,
            boolean expiringSoon,
            String sortBy,
            String sortDir,
            int requestedPage,
            int pageSize
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendPlayerFilters(whereSql, params, search, leagueId, clubId, position, foot, status,
                minValue, maxValue, maxAge, expiringSoon);

        String countSql = "SELECT COUNT(*) FROM vw_player_overview " + whereSql;
        Long totalObj = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalItems = totalObj != null ? totalObj : 0L;

        int totalPages = PageResult.computeTotalPages(totalItems, pageSize);
        int page = PageResult.clampPage(requestedPage, totalPages);
        int offset = (page - 1) * pageSize;

        String col = SORT_COLUMN_MAP.getOrDefault(sortBy != null ? sortBy : "value", "current_market_value");
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        String dataSql = BASE_PLAYER_SELECT + whereSql +
                " ORDER BY " + col + " " + dir + " NULLS LAST, full_name ASC LIMIT ? OFFSET ?";

        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(pageSize);
        dataParams.add(offset);

        List<PlayerOverview> items = totalItems == 0
                ? List.of()
                : jdbc.query(dataSql, PLAYER_OVERVIEW_MAPPER, dataParams.toArray());

        return new PageResult<>(items, page, pageSize, totalItems, totalPages);
    }

    private void appendPlayerFilters(
            StringBuilder whereSql,
            List<Object> params,
            String search,
            Long leagueId,
            Long clubId,
            String position,
            String foot,
            String status,
            BigDecimal minValue,
            BigDecimal maxValue,
            Integer maxAge,
            boolean expiringSoon
    ) {
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim() + "%";
            whereSql.append(" AND (full_name ILIKE ? OR nationality ILIKE ?)");
            params.add(pattern);
            params.add(pattern);
        }
        if (leagueId != null) {
            whereSql.append(" AND league_id = ?");
            params.add(leagueId);
        }
        if (clubId != null) {
            whereSql.append(" AND club_id = ?");
            params.add(clubId);
        }
        if (position != null && !position.isBlank()) {
            whereSql.append(" AND primary_position = ?");
            params.add(position.trim());
        }
        if (foot != null && !foot.isBlank()) {
            whereSql.append(" AND preferred_foot = ?");
            params.add(foot.trim());
        }
        if (status != null && !status.isBlank()) {
            whereSql.append(" AND availability_status = ?");
            params.add(status.trim());
        }
        if (minValue != null) {
            whereSql.append(" AND current_market_value >= ?");
            params.add(minValue);
        }
        if (maxValue != null) {
            whereSql.append(" AND current_market_value <= ?");
            params.add(maxValue);
        }
        if (maxAge != null) {
            whereSql.append(" AND age <= ?");
            params.add(maxAge);
        }
        if (expiringSoon) {
            whereSql.append(" AND contract_end_date IS NOT NULL AND contract_end_date <= (CURRENT_DATE + INTERVAL '12 months')");
        }
    }

    public List<PlayerOverview> findAllPlayersSimple() {
        return findPlayers(null, null, null, null, null, null, null, null, null, false, "name", "asc");
    }

    public List<PlayerOverview> findPlayersByClub(Long clubId) {
        return findPlayers(null, null, clubId, null, null, null, null, null, null, false, "value", "desc");
    }

    public PlayerOverview findPlayerById(Long playerId) {
        String sql = BASE_PLAYER_SELECT + "WHERE player_id = ?";
        List<PlayerOverview> list = jdbc.query(sql, PLAYER_OVERVIEW_MAPPER, playerId);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<String> findDistinctPositions() {
        String sql = "SELECT DISTINCT primary_position FROM vw_player_overview " +
                     "WHERE primary_position IS NOT NULL ORDER BY primary_position ASC";
        return jdbc.query(sql, (rs, rowNum) -> rs.getString("primary_position"));
    }

    public DashboardKpis fetchDashboardKpis() {
        String playerSql = "SELECT COUNT(*) AS total_players, COALESCE(SUM(current_market_value), 0) AS total_value FROM vw_player_overview";
        List<Object[]> pStats = jdbc.query(playerSql, (rs, rowNum) -> new Object[]{
                rs.getLong("total_players"),
                rs.getBigDecimal("total_value")
        });
        long totalPlayers = pStats.isEmpty() ? 0L : (Long) pStats.get(0)[0];
        BigDecimal totalValue = pStats.isEmpty() ? BigDecimal.ZERO : (BigDecimal) pStats.get(0)[1];

        BigDecimal totalTransferVol = jdbc.queryForObject("SELECT COALESCE(SUM(transfer_fee), 0) FROM transfer", BigDecimal.class);
        Long activeClubs = jdbc.queryForObject("SELECT COUNT(*) FROM club", Long.class);
        Long totalMatches = jdbc.queryForObject("SELECT COUNT(*) FROM match", Long.class);
        BigDecimal avgRating = jdbc.queryForObject("SELECT COALESCE(ROUND(AVG(rating), 2), 0) FROM player_match_stat", BigDecimal.class);

        return new DashboardKpis(
                totalPlayers,
                totalValue,
                totalTransferVol != null ? totalTransferVol : BigDecimal.ZERO,
                activeClubs != null ? activeClubs : 0L,
                totalMatches != null ? totalMatches : 0L,
                avgRating != null ? avgRating : BigDecimal.ZERO
        );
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

    public int updatePlayerDetails(
            Long playerId,
            BigDecimal currentMarketValue,
            String availabilityStatus,
            String primaryPosition,
            Long clubId
    ) {
        String sql = "UPDATE player SET current_market_value = ?, availability_status = ?, primary_position = ?, club_id = ? WHERE player_id = ?";
        return jdbc.update(sql, currentMarketValue, availabilityStatus, primaryPosition.trim(), clubId, playerId);
    }

    public int updatePlayerClub(Long playerId, Long clubId) {
        String sql = "UPDATE player SET club_id = ? WHERE player_id = ?";
        return jdbc.update(sql, clubId, playerId);
    }

    public int updatePlayerAvailability(Long playerId, String availabilityStatus) {
        String sql = "UPDATE player SET availability_status = ? WHERE player_id = ?";
        return jdbc.update(sql, availabilityStatus, playerId);
    }

    public int deletePlayer(Long playerId) {
        return jdbc.update("DELETE FROM player WHERE player_id = ?", playerId);
    }

    public List<ValueHistoryDto> findValueHistoryByPlayer(Long playerId) {
        String sql = "SELECT value_id, player_id, valuation_date, market_value " +
                     "FROM value_history WHERE player_id = ? ORDER BY valuation_date ASC, value_id ASC";
        return jdbc.query(sql, (rs, rowNum) -> new ValueHistoryDto(
                rs.getLong("value_id"),
                rs.getLong("player_id"),
                rs.getDate("valuation_date").toLocalDate(),
                rs.getBigDecimal("market_value")
        ), playerId);
    }

    public int insertValueHistory(Long playerId, LocalDate valuationDate, BigDecimal marketValue) {
        String sql = "INSERT INTO value_history (player_id, valuation_date, market_value) VALUES (?, ?, ?)";
        return jdbc.update(sql, playerId, Date.valueOf(valuationDate), marketValue);
    }

    public List<InjuryHistoryDto> findInjuriesByPlayer(Long playerId) {
        String sql = "SELECT injury_id, player_id, injury_type, start_date, expected_return_date " +
                     "FROM injury_history WHERE player_id = ? ORDER BY start_date DESC";
        return jdbc.query(sql, (rs, rowNum) -> new InjuryHistoryDto(
                rs.getLong("injury_id"),
                rs.getLong("player_id"),
                rs.getString("injury_type"),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("expected_return_date").toLocalDate()
        ), playerId);
    }

    public int insertInjury(Long playerId, String injuryType, LocalDate startDate, LocalDate expectedReturnDate) {
        String sql = "INSERT INTO injury_history (player_id, injury_type, start_date, expected_return_date) VALUES (?, ?, ?, ?)";
        return jdbc.update(sql, playerId, injuryType.trim(), Date.valueOf(startDate), Date.valueOf(expectedReturnDate));
    }

    public List<AdminInjuryDto> findAllInjuries() {
        String sql = "SELECT ih.injury_id, ih.player_id, (p.first_name || ' ' || p.last_name) AS player_name, " +
                     "COALESCE(c.name, 'Free Agent') AS club_name, ih.injury_type, ih.start_date, ih.expected_return_date " +
                     "FROM injury_history ih " +
                     "JOIN player p ON ih.player_id = p.player_id " +
                     "LEFT JOIN club c ON p.club_id = c.club_id " +
                     "ORDER BY ih.start_date DESC, ih.injury_id DESC";
        return jdbc.query(sql, (rs, rowNum) -> new AdminInjuryDto(
                rs.getLong("injury_id"),
                rs.getLong("player_id"),
                rs.getString("player_name"),
                rs.getString("club_name"),
                rs.getString("injury_type"),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("expected_return_date").toLocalDate()
        ));
    }

    public int deleteInjury(Long injuryId) {
        return jdbc.update("DELETE FROM injury_history WHERE injury_id = ?", injuryId);
    }
}
