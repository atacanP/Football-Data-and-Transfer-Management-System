package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.ClubFinancialDto;
import com.transfermarkt.model.ClubOption;
import com.transfermarkt.model.LeagueDto;
import com.transfermarkt.model.LeagueStandingDto;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class ClubRepository {

    public static final RowMapper<LeagueDto> LEAGUE_MAPPER = (rs, rowNum) -> new LeagueDto(
            rs.getLong("league_id"),
            rs.getString("name"),
            rs.getString("country"),
            rs.getInt("tier"),
            rs.getString("season")
    );

    public static final RowMapper<ClubFinancialDto> CLUB_FINANCIAL_MAPPER = (rs, rowNum) -> new ClubFinancialDto(
            rs.getLong("club_id"),
            rs.getString("club_name"),
            rs.getString("country"),
            rs.getObject("foundation_year", Integer.class),
            rs.getString("stadium_name"),
            rs.getBigDecimal("budget"),
            rs.getLong("league_id"),
            rs.getString("league_name"),
            rs.getInt("squad_size"),
            rs.getBigDecimal("total_squad_value"),
            rs.getBigDecimal("avg_player_age"),
            rs.getBigDecimal("weekly_wage_bill"),
            rs.getBigDecimal("annual_wage_bill"),
            rs.getBigDecimal("transfer_income"),
            rs.getBigDecimal("transfer_spending"),
            rs.getBigDecimal("net_transfer_balance")
    );

    private final LoggedJdbcExecutor jdbc;

    public ClubRepository(LoggedJdbcExecutor jdbc) {
        this.jdbc = jdbc;
    }

    public List<LeagueDto> findAllLeagues() {
        String sql = "SELECT league_id, name, country, tier, season FROM league ORDER BY tier ASC, name ASC";
        return jdbc.query(sql, LEAGUE_MAPPER);
    }

    public LeagueDto findLeagueById(Long leagueId) {
        String sql = "SELECT league_id, name, country, tier, season FROM league WHERE league_id = ?";
        List<LeagueDto> list = jdbc.query(sql, LEAGUE_MAPPER, leagueId);
        return list.isEmpty() ? null : list.get(0);
    }

    public int insertLeague(String name, String country, Integer tier, String season) {
        String sql = "INSERT INTO league (name, country, tier, season) VALUES (?, ?, ?, ?)";
        return jdbc.update(sql, name.trim(), country.trim(), tier, season.trim());
    }

    public int deleteLeague(Long leagueId) {
        return jdbc.update("DELETE FROM league WHERE league_id = ?", leagueId);
    }

    public List<LeagueStandingDto> findStandingsByLeague(Long leagueId) {
        String sql = "SELECT league_id, league_name, club_id, club_name, played, won, drawn, lost, " +
                     "goals_for, goals_against, goal_difference, points, squad_market_value " +
                     "FROM vw_league_standings WHERE league_id = ? " +
                     "ORDER BY points DESC, goal_difference DESC, goals_for DESC, club_name ASC";
        return jdbc.query(sql, (rs, rowNum) -> new LeagueStandingDto(
                rs.getLong("league_id"),
                rs.getString("league_name"),
                rs.getLong("club_id"),
                rs.getString("club_name"),
                rs.getInt("played"),
                rs.getInt("won"),
                rs.getInt("drawn"),
                rs.getInt("lost"),
                rs.getInt("goals_for"),
                rs.getInt("goals_against"),
                rs.getInt("goal_difference"),
                rs.getInt("points"),
                rs.getBigDecimal("squad_market_value")
        ), leagueId);
    }

    public List<ClubOption> findAllClubOptions() {
        String sql = "SELECT club_id, name, country FROM club ORDER BY name ASC";
        return jdbc.query(sql, (rs, rowNum) -> new ClubOption(
                rs.getLong("club_id"),
                rs.getString("name"),
                rs.getString("country")
        ));
    }

    public List<ClubFinancialDto> findAllClubFinancials() {
        String sql = "SELECT club_id, club_name, country, foundation_year, stadium_name, budget, league_id, league_name, " +
                     "squad_size, total_squad_value, avg_player_age, weekly_wage_bill, annual_wage_bill, " +
                     "transfer_income, transfer_spending, net_transfer_balance " +
                     "FROM vw_club_financials ORDER BY total_squad_value DESC, club_name ASC";
        return jdbc.query(sql, CLUB_FINANCIAL_MAPPER);
    }

    public ClubFinancialDto findClubFinancialById(Long clubId) {
        String sql = "SELECT club_id, club_name, country, foundation_year, stadium_name, budget, league_id, league_name, " +
                     "squad_size, total_squad_value, avg_player_age, weekly_wage_bill, annual_wage_bill, " +
                     "transfer_income, transfer_spending, net_transfer_balance " +
                     "FROM vw_club_financials WHERE club_id = ?";
        List<ClubFinancialDto> list = jdbc.query(sql, CLUB_FINANCIAL_MAPPER, clubId);
        return list.isEmpty() ? null : list.get(0);
    }

    public BigDecimal findClubBudget(Long clubId) {
        return jdbc.queryForObject("SELECT budget FROM club WHERE club_id = ?", BigDecimal.class, clubId);
    }

    public int insertClub(String name, Integer foundationYear, String country, String stadiumName, BigDecimal budget, Long leagueId) {
        String sql = "INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id) VALUES (?, ?, ?, ?, ?, ?)";
        return jdbc.update(sql, name.trim(), foundationYear, country.trim(),
                stadiumName != null && !stadiumName.isBlank() ? stadiumName.trim() : null, budget, leagueId);
    }

    public int updateClubBudgetAndStadium(Long clubId, BigDecimal budget, String stadiumName) {
        String sql = "UPDATE club SET budget = ?, stadium_name = ? WHERE club_id = ?";
        return jdbc.update(sql, budget, stadiumName != null ? stadiumName.trim() : null, clubId);
    }

    public int updateClub(Long clubId, BigDecimal budget, String stadiumName, Long leagueId) {
        String sql = "UPDATE club SET budget = ?, stadium_name = ?, league_id = ? WHERE club_id = ?";
        return jdbc.update(sql, budget, stadiumName != null && !stadiumName.isBlank() ? stadiumName.trim() : null, leagueId, clubId);
    }

    public int adjustClubBudget(Long clubId, BigDecimal delta) {
        String sql = "UPDATE club SET budget = budget + ? WHERE club_id = ?";
        return jdbc.update(sql, delta, clubId);
    }

    public int deleteClub(Long clubId) {
        return jdbc.update("DELETE FROM club WHERE club_id = ?", clubId);
    }
}
