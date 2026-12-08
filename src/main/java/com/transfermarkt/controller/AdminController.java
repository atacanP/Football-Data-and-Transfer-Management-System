package com.transfermarkt.controller;

import com.transfermarkt.model.ContractDto;
import com.transfermarkt.model.MatchDto;
import com.transfermarkt.model.NewPlayerForm;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.model.SqlQueryLogEntry;
import com.transfermarkt.model.TransferDto;
import com.transfermarkt.repository.AnalyticsRepository;
import com.transfermarkt.repository.ClubRepository;
import com.transfermarkt.repository.MatchStatRepository;
import com.transfermarkt.repository.ScoutingRepository;
import com.transfermarkt.repository.TransferContractRepository;
import com.transfermarkt.service.TransferContractService;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final int MAX_LOG_ROWS = 100;

    private static final List<String> DEFAULT_POSITIONS = List.of(
            "Goalkeeper",
            "Centre-Back",
            "Left-Back",
            "Right-Back",
            "Defensive Midfield",
            "Central Midfield",
            "Attacking Midfield",
            "Left Winger",
            "Right Winger",
            "Centre-Forward"
    );

    private static final List<String> AVAILABILITY_STATUSES = List.of(
            "Fit",
            "Injured",
            "Suspended"
    );

    private final ScoutingRepository scoutingRepo;
    private final ClubRepository clubRepo;
    private final TransferContractRepository transferContractRepo;
    private final TransferContractService transferContractService;
    private final MatchStatRepository matchStatRepo;
    private final AnalyticsRepository analyticsRepo;

    public AdminController(
            ScoutingRepository scoutingRepo,
            ClubRepository clubRepo,
            TransferContractRepository transferContractRepo,
            TransferContractService transferContractService,
            MatchStatRepository matchStatRepo,
            AnalyticsRepository analyticsRepo
    ) {
        this.scoutingRepo = scoutingRepo;
        this.clubRepo = clubRepo;
        this.transferContractRepo = transferContractRepo;
        this.transferContractService = transferContractService;
        this.matchStatRepo = matchStatRepo;
        this.analyticsRepo = analyticsRepo;
    }

    // ==================== 1. OVERVIEW ====================

    @GetMapping
    public String overview(Model model) {
        model.addAttribute("kpis", scoutingRepo.fetchDashboardKpis());
        model.addAttribute("operationCounts", analyticsRepo.countLogsByOperation());
        model.addAttribute("recentLogs", analyticsRepo.findLogs("ALL", "ALL", "", 8));
        model.addAttribute("activeAdminTab", "overview");
        return "admin/dashboard";
    }

    // ==================== 2. PLAYERS & VALUATIONS ====================

    @GetMapping("/players")
    public String players(
            @RequestParam(required = false) String search,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "25") int size,
            Model model
    ) {
        if (!model.containsAttribute("newPlayerForm")) {
            model.addAttribute("newPlayerForm", new NewPlayerForm());
        }
        int pageSize = PageResult.sanitizeSize(size, 25);
        PageResult<PlayerOverview> playerPage = scoutingRepo.findPlayersPage(
                search, null, null, null, null, null, null, null, null, false, "value", "desc",
                page, pageSize);
        model.addAttribute("playerPage", playerPage);
        model.addAttribute("players", playerPage.items());
        model.addAttribute("search", search != null ? search : "");
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("defaultPositions", DEFAULT_POSITIONS);
        model.addAttribute("availabilityStatuses", AVAILABILITY_STATUSES);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("activeAdminTab", "players");
        return "admin/players";
    }

    @PostMapping("/players/add")
    public String addPlayer(
            @ModelAttribute("newPlayerForm") NewPlayerForm form,
            RedirectAttributes redirectAttributes
    ) {
        try {
            scoutingRepo.insertPlayer(form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Registered player " + form.getFirstName() + " " + form.getLastName() + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to insert player: " + ex.getMostSpecificCause().getMessage());
            redirectAttributes.addFlashAttribute("newPlayerForm", form);
        }
        return "redirect:/admin/players";
    }

    @PostMapping("/players/update")
    public String updatePlayer(
            @RequestParam Long playerId,
            @RequestParam BigDecimal currentMarketValue,
            @RequestParam String availabilityStatus,
            @RequestParam String primaryPosition,
            @RequestParam(required = false) Long clubId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            int updated = scoutingRepo.updatePlayerDetails(
                    playerId, currentMarketValue, availabilityStatus, primaryPosition, clubId);
            if (updated > 0) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Updated player #" + playerId + " (value, status, position, club).");
            } else {
                redirectAttributes.addFlashAttribute("errorMessage", "Player #" + playerId + " not found.");
            }
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to update player #" + playerId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/players";
    }

    @PostMapping("/players/delete")
    public String deletePlayer(@RequestParam Long playerId, RedirectAttributes redirectAttributes) {
        try {
            int deleted = scoutingRepo.deletePlayer(playerId);
            if (deleted > 0) {
                redirectAttributes.addFlashAttribute("successMessage", "Deleted player #" + playerId + ".");
            } else {
                redirectAttributes.addFlashAttribute("errorMessage", "Player #" + playerId + " not found.");
            }
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete player #" + playerId + " (referenced by contracts/transfers/stats): " +
                            ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/players";
    }

    @PostMapping("/players/valuations/add")
    public String addValuation(
            @RequestParam Long playerId,
            @RequestParam LocalDate valuationDate,
            @RequestParam BigDecimal marketValue,
            RedirectAttributes redirectAttributes
    ) {
        try {
            scoutingRepo.insertValueHistory(playerId, valuationDate, marketValue);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Market valuation recorded for player #" + playerId + " (trg_sync_market_value synced current value).");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to record valuation: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/players";
    }

    // ==================== 3. TRANSFERS & CONTRACTS ====================

    @GetMapping("/transfers")
    public String transfersAndContracts(
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "25") int size,
            @RequestParam(required = false, defaultValue = "1") int cPage,
            @RequestParam(required = false, defaultValue = "25") int cSize,
            Model model
    ) {
        int transferSize = PageResult.sanitizeSize(size, 25);
        int contractSize = PageResult.sanitizeSize(cSize, 25);
        PageResult<TransferDto> transferPage = transferContractRepo.findTransfersPage(
                null, null, null, null, page, transferSize);
        PageResult<ContractDto> contractPage = transferContractRepo.findContractsPage(
                null, null, cPage, contractSize);

        model.addAttribute("transferPage", transferPage);
        model.addAttribute("transfers", transferPage.items());
        model.addAttribute("contractPage", contractPage);
        model.addAttribute("contracts", contractPage.items());
        model.addAttribute("players", scoutingRepo.findAllPlayersSimple());
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("agents", transferContractRepo.findAllAgents());
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("defaultEndDate", LocalDate.now().plusYears(4));
        model.addAttribute("activeAdminTab", "transfers");
        return "admin/transfers";
    }

    @PostMapping("/transfers/execute")
    public String executeTransfer(
            @RequestParam Long playerId,
            @RequestParam(required = false) Long toClubId,
            @RequestParam(required = false) Long agentId,
            @RequestParam(defaultValue = "0") BigDecimal transferFee,
            @RequestParam LocalDate transferDate,
            @RequestParam String contractType,
            @RequestParam(required = false) LocalDate newEndDate,
            @RequestParam(defaultValue = "0") BigDecimal weeklySalary,
            @RequestParam(required = false) BigDecimal buyoutClause,
            RedirectAttributes redirectAttributes
    ) {
        try {
            transferContractService.executeTransfer(
                    playerId, toClubId, agentId, transferFee, transferDate,
                    contractType, newEndDate, weeklySalary, buyoutClause
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Official transfer executed atomically (contract updated, transfer logged, player & club budgets synced).");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Transfer rolled back by database: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/transfers";
    }

    @PostMapping("/transfers/delete")
    public String deleteTransfer(@RequestParam Long transferId, RedirectAttributes redirectAttributes) {
        try {
            transferContractRepo.deleteTransfer(transferId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted transfer record #" + transferId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to delete transfer #" + transferId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/transfers";
    }

    @PostMapping("/contracts/renew")
    public String renewContract(
            @RequestParam Long playerId,
            @RequestParam Long clubId,
            @RequestParam(required = false) Long agentId,
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate,
            @RequestParam BigDecimal weeklySalary,
            @RequestParam(required = false) BigDecimal buyoutClause,
            RedirectAttributes redirectAttributes
    ) {
        try {
            transferContractService.renewContract(
                    playerId, clubId, agentId, startDate, endDate, weeklySalary, buyoutClause
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Contract renewed atomically for player #" + playerId + ".");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Contract renewal rejected (rolled back): " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/transfers";
    }

    @PostMapping("/contracts/terminate")
    public String terminateContract(@RequestParam Long contractId, RedirectAttributes redirectAttributes) {
        try {
            transferContractService.terminateContract(contractId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Contract #" + contractId + " terminated and player set to Free Agent.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to terminate contract #" + contractId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/transfers";
    }

    @PostMapping("/contracts/delete")
    public String deleteContract(@RequestParam Long contractId, RedirectAttributes redirectAttributes) {
        try {
            transferContractRepo.deleteContract(contractId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted contract #" + contractId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete contract #" + contractId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/transfers";
    }

    // ==================== 4. CLUBS & LEAGUES ====================

    @GetMapping("/clubs")
    public String clubsAndLeagues(Model model) {
        model.addAttribute("leagues", clubRepo.findAllLeagues());
        model.addAttribute("clubs", clubRepo.findAllClubFinancials());
        model.addAttribute("activeAdminTab", "clubs");
        return "admin/clubs";
    }

    @PostMapping("/leagues/add")
    public String addLeague(
            @RequestParam String name,
            @RequestParam String country,
            @RequestParam Integer tier,
            @RequestParam String season,
            RedirectAttributes redirectAttributes
    ) {
        try {
            clubRepo.insertLeague(name, country, tier, season);
            redirectAttributes.addFlashAttribute("successMessage", "Added league '" + name + "'.");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to add league: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/clubs";
    }

    @PostMapping("/leagues/delete")
    public String deleteLeague(@RequestParam Long leagueId, RedirectAttributes redirectAttributes) {
        try {
            clubRepo.deleteLeague(leagueId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted league #" + leagueId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete league #" + leagueId + " (has clubs or matches): " +
                            ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/clubs";
    }

    @PostMapping("/clubs/add")
    public String addClub(
            @RequestParam String name,
            @RequestParam(required = false) Integer foundationYear,
            @RequestParam String country,
            @RequestParam(required = false) String stadiumName,
            @RequestParam BigDecimal budget,
            @RequestParam Long leagueId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            clubRepo.insertClub(name, foundationYear, country, stadiumName, budget, leagueId);
            redirectAttributes.addFlashAttribute("successMessage", "Added club '" + name + "'.");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to add club: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/clubs";
    }

    @PostMapping("/clubs/update")
    public String updateClub(
            @RequestParam Long clubId,
            @RequestParam BigDecimal budget,
            @RequestParam(required = false) String stadiumName,
            @RequestParam Long leagueId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            clubRepo.updateClub(clubId, budget, stadiumName, leagueId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Updated club #" + clubId + " (budget, stadium, league).");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to update club #" + clubId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/clubs";
    }

    @PostMapping("/clubs/delete")
    public String deleteClub(@RequestParam Long clubId, RedirectAttributes redirectAttributes) {
        try {
            clubRepo.deleteClub(clubId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted club #" + clubId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete club #" + clubId + " (referenced by players/contracts/transfers/matches): " +
                            ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/clubs";
    }

    // ==================== 5. MATCHES & PLAYER STATS ====================

    @GetMapping("/matches")
    public String matchesAndStats(
            @RequestParam(required = false) Long matchId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "25") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 25);
        PageResult<MatchDto> matchPage = matchStatRepo.findMatchesPage(null, null, page, pageSize);
        List<MatchDto> matches = matchPage.items();
        MatchDto selectedMatch = null;
        if (matchId != null) {
            selectedMatch = matchStatRepo.findMatchById(matchId);
        } else if (!matches.isEmpty()) {
            selectedMatch = matches.get(0);
        }

        model.addAttribute("matchPage", matchPage);
        model.addAttribute("matches", matches);
        model.addAttribute("leagues", clubRepo.findAllLeagues());
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("selectedMatch", selectedMatch);
        if (selectedMatch != null) {
            model.addAttribute("matchStats", matchStatRepo.findStatsByMatch(selectedMatch.matchId()));
            model.addAttribute("homePlayers", scoutingRepo.findPlayersByClub(selectedMatch.homeClubId()));
            model.addAttribute("awayPlayers", scoutingRepo.findPlayersByClub(selectedMatch.awayClubId()));
        } else {
            model.addAttribute("matchStats", List.of());
            model.addAttribute("homePlayers", List.of());
            model.addAttribute("awayPlayers", List.of());
        }
        model.addAttribute("activeAdminTab", "matches");
        return "admin/matches";
    }

    @PostMapping("/matches/add")
    public String addMatch(
            @RequestParam Long leagueId,
            @RequestParam Long homeClubId,
            @RequestParam Long awayClubId,
            @RequestParam LocalDateTime matchDate,
            @RequestParam(required = false) Integer homeScore,
            @RequestParam(required = false) Integer awayScore,
            @RequestParam(required = false) String stadium,
            RedirectAttributes redirectAttributes
    ) {
        try {
            matchStatRepo.insertMatch(leagueId, homeClubId, awayClubId, matchDate, homeScore, awayScore, stadium);
            redirectAttributes.addFlashAttribute("successMessage", "Match fixture recorded.");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to record match: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/matches";
    }

    @PostMapping("/matches/score")
    public String updateScore(
            @RequestParam Long matchId,
            @RequestParam Integer homeScore,
            @RequestParam Integer awayScore,
            RedirectAttributes redirectAttributes
    ) {
        try {
            matchStatRepo.updateMatchScore(matchId, homeScore, awayScore);
            redirectAttributes.addFlashAttribute("successMessage", "Updated match #" + matchId + " scoreline.");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to update scoreline: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/matches?matchId=" + matchId;
    }

    @PostMapping("/matches/delete")
    public String deleteMatch(@RequestParam Long matchId, RedirectAttributes redirectAttributes) {
        try {
            matchStatRepo.deleteMatch(matchId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted match #" + matchId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete match #" + matchId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/matches";
    }

    @PostMapping("/matches/stats/add")
    public String addMatchStat(
            @RequestParam Long matchId,
            @RequestParam Long playerId,
            @RequestParam Integer minutesPlayed,
            @RequestParam(defaultValue = "0") Integer goals,
            @RequestParam(defaultValue = "0") Integer assists,
            @RequestParam(defaultValue = "0") Integer yellowCards,
            @RequestParam(defaultValue = "0") Integer redCards,
            @RequestParam(required = false) BigDecimal rating,
            RedirectAttributes redirectAttributes
    ) {
        try {
            matchStatRepo.insertPlayerMatchStat(
                    matchId, playerId, minutesPlayed, goals, assists, yellowCards, redCards, rating);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Player match stat logged for match #" + matchId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to log match stat: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/matches?matchId=" + matchId;
    }

    @PostMapping("/matches/stats/delete")
    public String deleteMatchStat(
            @RequestParam Long statId,
            @RequestParam(required = false) Long matchId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            matchStatRepo.deletePlayerMatchStat(statId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted match stat #" + statId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to delete stat #" + statId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return matchId != null ? "redirect:/admin/matches?matchId=" + matchId : "redirect:/admin/matches";
    }

    // ==================== 6. AGENTS & INJURIES ====================

    @GetMapping("/agents")
    public String agentsAndInjuries(Model model) {
        model.addAttribute("agents", transferContractRepo.findAllAgents());
        model.addAttribute("injuries", scoutingRepo.findAllInjuries());
        model.addAttribute("players", scoutingRepo.findAllPlayersSimple());
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("activeAdminTab", "agents");
        return "admin/agents";
    }

    @PostMapping("/agents/add")
    public String addAgent(
            @RequestParam String name,
            @RequestParam(required = false) String agencyName,
            @RequestParam String contactEmail,
            RedirectAttributes redirectAttributes
    ) {
        try {
            transferContractRepo.insertAgent(name, agencyName, contactEmail);
            redirectAttributes.addFlashAttribute("successMessage", "Added FIFA agent '" + name + "'.");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to add agent: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/agents";
    }

    @PostMapping("/agents/update")
    public String updateAgent(
            @RequestParam Long agentId,
            @RequestParam String name,
            @RequestParam(required = false) String agencyName,
            @RequestParam String contactEmail,
            RedirectAttributes redirectAttributes
    ) {
        try {
            transferContractRepo.updateAgent(agentId, name, agencyName, contactEmail);
            redirectAttributes.addFlashAttribute("successMessage", "Updated agent #" + agentId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to update agent #" + agentId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/agents";
    }

    @PostMapping("/agents/delete")
    public String deleteAgent(@RequestParam Long agentId, RedirectAttributes redirectAttributes) {
        try {
            transferContractRepo.deleteAgent(agentId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted agent #" + agentId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete agent #" + agentId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/agents";
    }

    @PostMapping("/injuries/add")
    public String addInjury(
            @RequestParam Long playerId,
            @RequestParam String injuryType,
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate expectedReturnDate,
            RedirectAttributes redirectAttributes
    ) {
        try {
            scoutingRepo.insertInjury(playerId, injuryType, startDate, expectedReturnDate);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Injury logged for player #" + playerId + " (trg_sync_injury_status synced availability).");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to log injury: " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/agents";
    }

    @PostMapping("/injuries/delete")
    public String deleteInjury(@RequestParam Long injuryId, RedirectAttributes redirectAttributes) {
        try {
            scoutingRepo.deleteInjury(injuryId);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted injury record #" + injuryId + ".");
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to delete injury #" + injuryId + ": " + ex.getMostSpecificCause().getMessage());
        }
        return "redirect:/admin/agents";
    }

    // ==================== 7. SQL AUDIT LOG ====================

    @GetMapping("/logs")
    public String auditLogs(
            @RequestParam(required = false, defaultValue = "ALL") String operationType,
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false, defaultValue = "") String querySearch,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 50);
        PageResult<SqlQueryLogEntry> logPage = analyticsRepo.findLogsPage(
                operationType, status, querySearch, page, pageSize);
        model.addAttribute("logPage", logPage);
        model.addAttribute("logs", logPage.items());
        model.addAttribute("operationCounts", analyticsRepo.countLogsByOperation());
        model.addAttribute("selectedOperation", operationType);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("querySearch", querySearch);
        model.addAttribute("activeAdminTab", "logs");
        return "admin/logs";
    }
}
