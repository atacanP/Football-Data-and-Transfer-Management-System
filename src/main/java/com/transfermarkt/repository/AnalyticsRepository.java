package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.AgentDto;
import com.transfermarkt.model.ClubFinancialDto;
import com.transfermarkt.model.GlobalSearchResults;
import com.transfermarkt.model.LeagueDto;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.PlayerComparisonDto;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.model.SqlQueryLogEntry;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AnalyticsRepository {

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
    private final ScoutingRepository scoutingRepository;

    public AnalyticsRepository(LoggedJdbcExecutor jdbc, ScoutingRepository scoutingRepository) {
        this.jdbc = jdbc;
        this.scoutingRepository = scoutingRepository;
    }

    public List<PlayerOverview> findTopMarketValuePlayers(int limit) {
        String sql = "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                     "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                     "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                     "FROM vw_player_overview ORDER BY current_market_value DESC NULLS LAST LIMIT ?";
        return jdbc.query(sql, ScoutingRepository.PLAYER_OVERVIEW_MAPPER, limit);
    }

    public List<PlayerOverview> findTopGoalContributors(int limit) {
        String sql = "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                     "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                     "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                     "FROM vw_player_overview ORDER BY (total_goals + total_assists) DESC, total_goals DESC, avg_rating DESC LIMIT ?";
        return jdbc.query(sql, ScoutingRepository.PLAYER_OVERVIEW_MAPPER, limit);
    }

    public List<PlayerOverview> findTopScorersByLeague(Long leagueId, int limit) {
        String sql = "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                     "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                     "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                     "FROM vw_player_overview WHERE league_id = ? ORDER BY total_goals DESC, avg_rating DESC LIMIT ?";
        return jdbc.query(sql, ScoutingRepository.PLAYER_OVERVIEW_MAPPER, leagueId, limit);
    }

    public List<PlayerOverview> findTopAssistsByLeague(Long leagueId, int limit) {
        String sql = "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                     "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                     "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                     "FROM vw_player_overview WHERE league_id = ? ORDER BY total_assists DESC, avg_rating DESC LIMIT ?";
        return jdbc.query(sql, ScoutingRepository.PLAYER_OVERVIEW_MAPPER, leagueId, limit);
    }

    public List<PlayerOverview> findTopRatedByLeague(Long leagueId, int limit) {
        String sql = "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                     "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                     "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                     "FROM vw_player_overview WHERE league_id = ? AND appearances > 0 ORDER BY avg_rating DESC, total_goals DESC LIMIT ?";
        return jdbc.query(sql, ScoutingRepository.PLAYER_OVERVIEW_MAPPER, leagueId, limit);
    }

    public GlobalSearchResults globalSearch(String q) {
        if (q == null || q.isBlank()) {
            return new GlobalSearchResults(List.of(), List.of(), List.of(), List.of());
        }
        String pattern = "%" + q.trim() + "%";

        List<PlayerOverview> players = jdbc.query(
                "SELECT player_id, full_name, age, date_of_birth, nationality, primary_position, preferred_foot, " +
                "current_market_value, availability_status, club_id, club_name, league_id, league_name, " +
                "contract_end_date, weekly_salary, buyout_clause, agent_name, appearances, total_goals, total_assists, avg_rating " +
                "FROM vw_player_overview WHERE full_name ILIKE ? OR nationality ILIKE ? OR club_name ILIKE ? " +
                "ORDER BY current_market_value DESC LIMIT 20",
                ScoutingRepository.PLAYER_OVERVIEW_MAPPER, pattern, pattern, pattern
        );

        List<ClubFinancialDto> clubs = jdbc.query(
                "SELECT club_id, club_name, country, foundation_year, stadium_name, budget, league_id, league_name, " +
                "squad_size, total_squad_value, avg_player_age, weekly_wage_bill, annual_wage_bill, " +
                "transfer_income, transfer_spending, net_transfer_balance " +
                "FROM vw_club_financials WHERE club_name ILIKE ? OR country ILIKE ? OR stadium_name ILIKE ? " +
                "ORDER BY total_squad_value DESC LIMIT 15",
                ClubRepository.CLUB_FINANCIAL_MAPPER, pattern, pattern, pattern
        );

        List<LeagueDto> leagues = jdbc.query(
                "SELECT league_id, name, country, tier, season FROM league " +
                "WHERE name ILIKE ? OR country ILIKE ? ORDER BY tier ASC, name ASC LIMIT 10",
                ClubRepository.LEAGUE_MAPPER, pattern, pattern
        );

        List<AgentDto> agents = jdbc.query(
                "SELECT a.agent_id, a.name, a.agency_name, a.contact_email, " +
                "COUNT(DISTINCT ct.player_id)::integer AS player_count, " +
                "COALESCE(SUM(p.current_market_value), 0) AS total_portfolio_value " +
                "FROM agent a " +
                "LEFT JOIN contract ct ON a.agent_id = ct.agent_id AND ct.status = 'Active' " +
                "LEFT JOIN player p ON ct.player_id = p.player_id " +
                "WHERE a.name ILIKE ? OR a.agency_name ILIKE ? " +
                "GROUP BY a.agent_id, a.name, a.agency_name, a.contact_email " +
                "ORDER BY total_portfolio_value DESC LIMIT 10",
                TransferContractRepository.AGENT_MAPPER, pattern, pattern
        );

        return new GlobalSearchResults(players, clubs, leagues, agents);
    }

    public PlayerComparisonDto buildPlayerComparison(Long playerId) {
        if (playerId == null) {
            return null;
        }
        PlayerOverview overview = scoutingRepository.findPlayerById(playerId);
        if (overview == null) {
            return null;
        }

        BigDecimal careerFees = jdbc.queryForObject(
                "SELECT COALESCE(SUM(transfer_fee), 0) FROM transfer WHERE player_id = ?",
                BigDecimal.class, playerId
        );
        Integer injuryCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM injury_history WHERE player_id = ?",
                Integer.class, playerId
        );
        List<int[]> statAgg = jdbc.query(
                "SELECT COALESCE(SUM(minutes_played), 0)::int AS mins, " +
                "COALESCE(SUM(yellow_cards), 0)::int AS yc, " +
                "COALESCE(SUM(red_cards), 0)::int AS rc " +
                "FROM player_match_stat WHERE player_id = ?",
                (rs, rowNum) -> new int[]{rs.getInt("mins"), rs.getInt("yc"), rs.getInt("rc")},
                playerId
        );

        int mins = statAgg.isEmpty() ? 0 : statAgg.get(0)[0];
        int yc = statAgg.isEmpty() ? 0 : statAgg.get(0)[1];
        int rc = statAgg.isEmpty() ? 0 : statAgg.get(0)[2];

        int ga = (overview.totalGoals() != null ? overview.totalGoals() : 0) +
                 (overview.totalAssists() != null ? overview.totalAssists() : 0);
        BigDecimal gaPer90 = mins > 0
                ? BigDecimal.valueOf(ga * 90.0 / mins).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        return new PlayerComparisonDto(
                overview,
                careerFees != null ? careerFees : BigDecimal.ZERO,
                injuryCount != null ? injuryCount : 0,
                mins,
                yc,
                rc,
                gaPer90
        );
    }

    public List<SqlQueryLogEntry> findLogs(String operationType, String status, String querySearch, int limit) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendLogFilters(whereSql, params, operationType, status, querySearch);
        String sql = "SELECT log_id, executed_query, execution_timestamp, operation_type, execution_status " +
                "FROM sql_query_log " + whereSql + " ORDER BY execution_timestamp DESC, log_id DESC LIMIT ?";
        params.add(limit);
        return jdbc.queryUnlogged(sql, LOG_ENTRY_MAPPER, params.toArray());
    }

    public PageResult<SqlQueryLogEntry> findLogsPage(
            String operationType,
            String status,
            String querySearch,
            int requestedPage,
            int pageSize
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendLogFilters(whereSql, params, operationType, status, querySearch);

        String countSql = "SELECT COUNT(*) FROM sql_query_log " + whereSql;
        Long totalObj = jdbc.queryForObjectUnlogged(countSql, Long.class, params.toArray());
        long totalItems = totalObj != null ? totalObj : 0L;

        int totalPages = PageResult.computeTotalPages(totalItems, pageSize);
        int page = PageResult.clampPage(requestedPage, totalPages);
        int offset = (page - 1) * pageSize;

        String dataSql = "SELECT log_id, executed_query, execution_timestamp, operation_type, execution_status " +
                "FROM sql_query_log " + whereSql +
                " ORDER BY execution_timestamp DESC, log_id DESC LIMIT ? OFFSET ?";
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(pageSize);
        dataParams.add(offset);

        List<SqlQueryLogEntry> items = totalItems == 0
                ? List.of()
                : jdbc.queryUnlogged(dataSql, LOG_ENTRY_MAPPER, dataParams.toArray());

        return new PageResult<>(items, page, pageSize, totalItems, totalPages);
    }

    private void appendLogFilters(
            StringBuilder whereSql,
            List<Object> params,
            String operationType,
            String status,
            String querySearch
    ) {
        if (operationType != null && !operationType.isBlank() && !"ALL".equalsIgnoreCase(operationType)) {
            whereSql.append(" AND operation_type = ?");
            params.add(operationType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            whereSql.append(" AND execution_status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (querySearch != null && !querySearch.isBlank()) {
            whereSql.append(" AND executed_query ILIKE ?");
            params.add("%" + querySearch.trim() + "%");
        }
    }

    public Map<String, Long> countLogsByOperation() {
        String sql = "SELECT operation_type, COUNT(*) AS cnt FROM sql_query_log GROUP BY operation_type ORDER BY operation_type ASC";
        List<Object[]> rows = jdbc.queryUnlogged(sql, (rs, rowNum) -> new Object[]{
                rs.getString("operation_type"),
                rs.getLong("cnt")
        });
        Map<String, Long> map = new LinkedHashMap<>();
        for (Object[] r : rows) {
            map.put((String) r[0], (Long) r[1]);
        }
        return map;
    }
}
