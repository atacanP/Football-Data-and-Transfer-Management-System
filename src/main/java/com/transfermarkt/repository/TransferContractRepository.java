package com.transfermarkt.repository;

import com.transfermarkt.db.LoggedJdbcExecutor;
import com.transfermarkt.model.AgentDto;
import com.transfermarkt.model.ContractDto;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.TransferDto;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Repository
public class TransferContractRepository {

    private static final RowMapper<TransferDto> TRANSFER_MAPPER = (rs, rowNum) -> new TransferDto(
            rs.getLong("transfer_id"),
            rs.getLong("player_id"),
            rs.getString("player_name"),
            rs.getObject("from_club_id") instanceof Number n1 ? n1.longValue() : null,
            rs.getString("from_club_name"),
            rs.getObject("to_club_id") instanceof Number n2 ? n2.longValue() : null,
            rs.getString("to_club_name"),
            rs.getBigDecimal("transfer_fee"),
            rs.getDate("transfer_date").toLocalDate(),
            rs.getString("contract_type")
    );

    private static final RowMapper<ContractDto> CONTRACT_MAPPER = (rs, rowNum) -> new ContractDto(
            rs.getLong("contract_id"),
            rs.getLong("player_id"),
            rs.getString("player_name"),
            rs.getLong("club_id"),
            rs.getString("club_name"),
            rs.getObject("agent_id") instanceof Number n3 ? n3.longValue() : null,
            rs.getString("agent_name"),
            rs.getDate("start_date").toLocalDate(),
            rs.getDate("end_date").toLocalDate(),
            rs.getBigDecimal("weekly_salary"),
            rs.getBigDecimal("buyout_clause"),
            rs.getString("status")
    );

    public static final RowMapper<AgentDto> AGENT_MAPPER = (rs, rowNum) -> new AgentDto(
            rs.getLong("agent_id"),
            rs.getString("name"),
            rs.getString("agency_name"),
            rs.getString("contact_email"),
            rs.getInt("player_count"),
            rs.getBigDecimal("total_portfolio_value")
    );

    private static final String BASE_TRANSFER_SELECT =
            "SELECT t.transfer_id, t.player_id, (p.first_name || ' ' || p.last_name) AS player_name, " +
            "t.from_club_id, COALESCE(fc.name, 'Free Agent') AS from_club_name, " +
            "t.to_club_id, COALESCE(tc.name, 'Free Agent') AS to_club_name, " +
            "t.transfer_fee, t.transfer_date, t.contract_type " +
            "FROM transfer t " +
            "JOIN player p ON t.player_id = p.player_id " +
            "LEFT JOIN club fc ON t.from_club_id = fc.club_id " +
            "LEFT JOIN club tc ON t.to_club_id = tc.club_id ";

    private static final String BASE_CONTRACT_SELECT =
            "SELECT ct.contract_id, ct.player_id, (p.first_name || ' ' || p.last_name) AS player_name, " +
            "ct.club_id, c.name AS club_name, ct.agent_id, COALESCE(a.name, '-') AS agent_name, " +
            "ct.start_date, ct.end_date, ct.weekly_salary, ct.buyout_clause, ct.status " +
            "FROM contract ct " +
            "JOIN player p ON ct.player_id = p.player_id " +
            "JOIN club c ON ct.club_id = c.club_id " +
            "LEFT JOIN agent a ON ct.agent_id = a.agent_id ";

    private final LoggedJdbcExecutor jdbc;

    public TransferContractRepository(LoggedJdbcExecutor jdbc) {
        this.jdbc = jdbc;
    }

    public List<TransferDto> findTransfers(Integer year, String contractType, BigDecimal minFee, Long clubId) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendTransferFilters(whereSql, params, year, contractType, minFee, clubId);
        String sql = BASE_TRANSFER_SELECT + whereSql + " ORDER BY t.transfer_date DESC, t.transfer_id DESC";
        return jdbc.query(sql, TRANSFER_MAPPER, params.toArray());
    }

    public PageResult<TransferDto> findTransfersPage(
            Integer year,
            String contractType,
            BigDecimal minFee,
            Long clubId,
            int requestedPage,
            int pageSize
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendTransferFilters(whereSql, params, year, contractType, minFee, clubId);

        String countSql = "SELECT COUNT(*) FROM transfer t " + whereSql;
        Long totalObj = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalItems = totalObj != null ? totalObj : 0L;

        int totalPages = PageResult.computeTotalPages(totalItems, pageSize);
        int page = PageResult.clampPage(requestedPage, totalPages);
        int offset = (page - 1) * pageSize;

        String dataSql = BASE_TRANSFER_SELECT + whereSql +
                " ORDER BY t.transfer_date DESC, t.transfer_id DESC LIMIT ? OFFSET ?";
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(pageSize);
        dataParams.add(offset);

        List<TransferDto> items = totalItems == 0
                ? List.of()
                : jdbc.query(dataSql, TRANSFER_MAPPER, dataParams.toArray());

        return new PageResult<>(items, page, pageSize, totalItems, totalPages);
    }

    private void appendTransferFilters(
            StringBuilder whereSql,
            List<Object> params,
            Integer year,
            String contractType,
            BigDecimal minFee,
            Long clubId
    ) {
        if (year != null) {
            whereSql.append(" AND EXTRACT(YEAR FROM t.transfer_date) = ?");
            params.add(year);
        }
        if (contractType != null && !contractType.isBlank()) {
            whereSql.append(" AND t.contract_type = ?");
            params.add(contractType.trim());
        }
        if (minFee != null) {
            whereSql.append(" AND t.transfer_fee >= ?");
            params.add(minFee);
        }
        if (clubId != null) {
            whereSql.append(" AND (t.from_club_id = ? OR t.to_club_id = ?)");
            params.add(clubId);
            params.add(clubId);
        }
    }

    public List<TransferDto> findTransfersByPlayer(Long playerId) {
        String sql = BASE_TRANSFER_SELECT + "WHERE t.player_id = ? ORDER BY t.transfer_date DESC, t.transfer_id DESC";
        return jdbc.query(sql, TRANSFER_MAPPER, playerId);
    }

    public List<TransferDto> findTransfersByClub(Long clubId) {
        String sql = BASE_TRANSFER_SELECT + "WHERE t.from_club_id = ? OR t.to_club_id = ? ORDER BY t.transfer_date DESC";
        return jdbc.query(sql, TRANSFER_MAPPER, clubId, clubId);
    }

    public List<TransferDto> findLatestTransfers(int limit) {
        String sql = BASE_TRANSFER_SELECT + "ORDER BY t.transfer_date DESC, t.transfer_id DESC LIMIT ?";
        return jdbc.query(sql, TRANSFER_MAPPER, limit);
    }

    public int insertTransfer(Long playerId, Long fromClubId, Long toClubId, BigDecimal fee, LocalDate date, String contractType) {
        String sql = "INSERT INTO transfer (player_id, from_club_id, to_club_id, transfer_fee, transfer_date, contract_type) " +
                     "VALUES (?, ?, ?, ?, ?, ?)";
        return jdbc.update(sql, playerId, fromClubId, toClubId, fee, Date.valueOf(date), contractType);
    }

    public int deleteTransfer(Long transferId) {
        return jdbc.update("DELETE FROM transfer WHERE transfer_id = ?", transferId);
    }

    public List<ContractDto> findContracts(String status, Long clubId) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendContractFilters(whereSql, params, status, clubId);
        String sql = BASE_CONTRACT_SELECT + whereSql +
                " ORDER BY CASE WHEN ct.status = 'Active' THEN 0 ELSE 1 END, ct.end_date ASC";
        return jdbc.query(sql, CONTRACT_MAPPER, params.toArray());
    }

    public PageResult<ContractDto> findContractsPage(
            String status,
            Long clubId,
            int requestedPage,
            int pageSize
    ) {
        StringBuilder whereSql = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendContractFilters(whereSql, params, status, clubId);

        String countSql = "SELECT COUNT(*) FROM contract ct " + whereSql;
        Long totalObj = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalItems = totalObj != null ? totalObj : 0L;

        int totalPages = PageResult.computeTotalPages(totalItems, pageSize);
        int page = PageResult.clampPage(requestedPage, totalPages);
        int offset = (page - 1) * pageSize;

        String dataSql = BASE_CONTRACT_SELECT + whereSql +
                " ORDER BY CASE WHEN ct.status = 'Active' THEN 0 ELSE 1 END, ct.end_date ASC LIMIT ? OFFSET ?";
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(pageSize);
        dataParams.add(offset);

        List<ContractDto> items = totalItems == 0
                ? List.of()
                : jdbc.query(dataSql, CONTRACT_MAPPER, dataParams.toArray());

        return new PageResult<>(items, page, pageSize, totalItems, totalPages);
    }

    private void appendContractFilters(
            StringBuilder whereSql,
            List<Object> params,
            String status,
            Long clubId
    ) {
        if (status != null && !status.isBlank()) {
            whereSql.append(" AND ct.status = ?");
            params.add(status.trim());
        }
        if (clubId != null) {
            whereSql.append(" AND ct.club_id = ?");
            params.add(clubId);
        }
    }

    public List<ContractDto> findContractsByPlayer(Long playerId) {
        String sql = BASE_CONTRACT_SELECT + "WHERE ct.player_id = ? ORDER BY ct.start_date DESC, ct.contract_id DESC";
        return jdbc.query(sql, CONTRACT_MAPPER, playerId);
    }

    public ContractDto findActiveContractByPlayer(Long playerId) {
        String sql = BASE_CONTRACT_SELECT + "WHERE ct.player_id = ? AND ct.status = 'Active' ORDER BY ct.end_date DESC LIMIT 1";
        List<ContractDto> list = jdbc.query(sql, CONTRACT_MAPPER, playerId);
        return list.isEmpty() ? null : list.get(0);
    }

    public ContractDto findContractById(Long contractId) {
        String sql = BASE_CONTRACT_SELECT + "WHERE ct.contract_id = ?";
        List<ContractDto> list = jdbc.query(sql, CONTRACT_MAPPER, contractId);
        return list.isEmpty() ? null : list.get(0);
    }

    public int updateActiveContractsStatusForPlayer(Long playerId, String newStatus) {
        String sql = "UPDATE contract SET status = ? WHERE player_id = ? AND status = 'Active'";
        return jdbc.update(sql, newStatus, playerId);
    }

    public int updateContractStatus(Long contractId, String newStatus) {
        String sql = "UPDATE contract SET status = ? WHERE contract_id = ?";
        return jdbc.update(sql, newStatus, contractId);
    }

    public int deleteContract(Long contractId) {
        return jdbc.update("DELETE FROM contract WHERE contract_id = ?", contractId);
    }

    public int insertContract(
            Long playerId,
            Long clubId,
            Long agentId,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal weeklySalary,
            BigDecimal buyoutClause,
            String status
    ) {
        String sql = "INSERT INTO contract (player_id, club_id, agent_id, start_date, end_date, weekly_salary, buyout_clause, status) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        return jdbc.update(sql, playerId, clubId, agentId, Date.valueOf(startDate), Date.valueOf(endDate),
                weeklySalary, buyoutClause, status);
    }

    public List<AgentDto> findAllAgents() {
        String sql = "SELECT a.agent_id, a.name, a.agency_name, a.contact_email, " +
                     "COUNT(DISTINCT ct.player_id)::integer AS player_count, " +
                     "COALESCE(SUM(p.current_market_value), 0) AS total_portfolio_value " +
                     "FROM agent a " +
                     "LEFT JOIN contract ct ON a.agent_id = ct.agent_id AND ct.status = 'Active' " +
                     "LEFT JOIN player p ON ct.player_id = p.player_id " +
                     "GROUP BY a.agent_id, a.name, a.agency_name, a.contact_email " +
                     "ORDER BY total_portfolio_value DESC, a.name ASC";
        return jdbc.query(sql, AGENT_MAPPER);
    }

    public int insertAgent(String name, String agencyName, String contactEmail) {
        String sql = "INSERT INTO agent (name, agency_name, contact_email) VALUES (?, ?, ?)";
        return jdbc.update(sql, name.trim(),
                agencyName != null && !agencyName.isBlank() ? agencyName.trim() : null,
                contactEmail.trim());
    }

    public int updateAgent(Long agentId, String name, String agencyName, String contactEmail) {
        String sql = "UPDATE agent SET name = ?, agency_name = ?, contact_email = ? WHERE agent_id = ?";
        return jdbc.update(sql, name.trim(),
                agencyName != null && !agencyName.isBlank() ? agencyName.trim() : null,
                contactEmail.trim(), agentId);
    }

    public int deleteAgent(Long agentId) {
        return jdbc.update("DELETE FROM agent WHERE agent_id = ?", agentId);
    }
}
