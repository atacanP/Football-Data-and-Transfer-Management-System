package com.transfermarkt.controller;

import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.PlayerComparisonDto;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.model.ValueHistoryDto;
import com.transfermarkt.repository.AnalyticsRepository;
import com.transfermarkt.repository.ClubRepository;
import com.transfermarkt.repository.MatchStatRepository;
import com.transfermarkt.repository.ScoutingRepository;
import com.transfermarkt.repository.TransferContractRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Controller
public class PlayerController {

    private final ScoutingRepository scoutingRepo;
    private final ClubRepository clubRepo;
    private final TransferContractRepository transferContractRepo;
    private final MatchStatRepository matchStatRepo;
    private final AnalyticsRepository analyticsRepo;

    public PlayerController(
            ScoutingRepository scoutingRepo,
            ClubRepository clubRepo,
            TransferContractRepository transferContractRepo,
            MatchStatRepository matchStatRepo,
            AnalyticsRepository analyticsRepo
    ) {
        this.scoutingRepo = scoutingRepo;
        this.clubRepo = clubRepo;
        this.transferContractRepo = transferContractRepo;
        this.matchStatRepo = matchStatRepo;
        this.analyticsRepo = analyticsRepo;
    }

    @GetMapping("/")
    public String dashboard(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long leagueId,
            @RequestParam(required = false) Long clubId,
            @RequestParam(required = false) String position,
            @RequestParam(required = false) String foot,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) BigDecimal minValue,
            @RequestParam(required = false) BigDecimal maxValue,
            @RequestParam(required = false) Integer maxAge,
            @RequestParam(required = false, defaultValue = "false") boolean expiringSoon,
            @RequestParam(required = false, defaultValue = "value") String sortBy,
            @RequestParam(required = false, defaultValue = "desc") String sortDir,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 50);
        PageResult<PlayerOverview> playerPage = scoutingRepo.findPlayersPage(
                search, leagueId, clubId, position, foot, status,
                minValue, maxValue, maxAge, expiringSoon, sortBy, sortDir,
                page, pageSize
        );
        model.addAttribute("playerPage", playerPage);
        model.addAttribute("players", playerPage.items());
        model.addAttribute("kpis", scoutingRepo.fetchDashboardKpis());
        model.addAttribute("leagues", clubRepo.findAllLeagues());
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("positions", scoutingRepo.findDistinctPositions());
        model.addAttribute("topValued", analyticsRepo.findTopMarketValuePlayers(5));
        model.addAttribute("latestTransfers", transferContractRepo.findLatestTransfers(5));
        model.addAttribute("topContributors", analyticsRepo.findTopGoalContributors(5));

        model.addAttribute("search", search != null ? search : "");
        model.addAttribute("selectedLeagueId", leagueId);
        model.addAttribute("selectedClubId", clubId);
        model.addAttribute("selectedPosition", position != null ? position : "");
        model.addAttribute("selectedFoot", foot != null ? foot : "");
        model.addAttribute("selectedStatus", status != null ? status : "");
        model.addAttribute("minValue", minValue);
        model.addAttribute("maxValue", maxValue);
        model.addAttribute("maxAge", maxAge);
        model.addAttribute("expiringSoon", expiringSoon);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("sortDir", sortDir);
        model.addAttribute("activePage", "directory");
        return "index";
    }

    @GetMapping("/search")
    public String globalSearch(@RequestParam(required = false, defaultValue = "") String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("results", analyticsRepo.globalSearch(q));
        model.addAttribute("activePage", "directory");
        return "search";
    }

    @GetMapping("/players/{id}")
    public String playerProfile(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        PlayerOverview player = scoutingRepo.findPlayerById(id);
        if (player == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Player #" + id + " was not found.");
            return "redirect:/";
        }

        List<ValueHistoryDto> valueHistory = scoutingRepo.findValueHistoryByPlayer(id);
        BigDecimal peakValue = valueHistory.stream()
                .map(ValueHistoryDto::marketValue)
                .max(BigDecimal::compareTo)
                .orElse(player.currentMarketValue());

        BigDecimal changePct = BigDecimal.ZERO;
        if (valueHistory.size() >= 2) {
            BigDecimal prev = valueHistory.get(valueHistory.size() - 2).marketValue();
            BigDecimal curr = valueHistory.get(valueHistory.size() - 1).marketValue();
            if (prev != null && prev.compareTo(BigDecimal.ZERO) > 0 && curr != null) {
                changePct = curr.subtract(prev)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prev, 1, RoundingMode.HALF_UP);
            }
        }

        model.addAttribute("player", player);
        model.addAttribute("valueHistory", valueHistory);
        model.addAttribute("peakValue", peakValue);
        model.addAttribute("valueChangePct", changePct);
        model.addAttribute("matchStats", matchStatRepo.findStatsByPlayer(id));
        model.addAttribute("transfers", transferContractRepo.findTransfersByPlayer(id));
        model.addAttribute("contracts", transferContractRepo.findContractsByPlayer(id));
        model.addAttribute("injuries", scoutingRepo.findInjuriesByPlayer(id));
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("activePage", "directory");
        return "player-profile";
    }

    @GetMapping("/compare")
    public String comparePlayers(
            @RequestParam(required = false) Long player1Id,
            @RequestParam(required = false) Long player2Id,
            Model model
    ) {
        List<PlayerOverview> allPlayers = scoutingRepo.findAllPlayersSimple();
        if (player1Id == null && allPlayers.size() >= 1) {
            player1Id = allPlayers.get(0).playerId();
        }
        if (player2Id == null && allPlayers.size() >= 2) {
            player2Id = allPlayers.get(1).playerId();
        }

        PlayerComparisonDto p1 = analyticsRepo.buildPlayerComparison(player1Id);
        PlayerComparisonDto p2 = analyticsRepo.buildPlayerComparison(player2Id);

        model.addAttribute("allPlayers", allPlayers);
        model.addAttribute("player1Id", player1Id);
        model.addAttribute("player2Id", player2Id);
        model.addAttribute("p1", p1);
        model.addAttribute("p2", p2);
        model.addAttribute("activePage", "compare");
        return "compare";
    }
}
