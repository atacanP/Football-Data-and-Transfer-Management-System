package com.transfermarkt.controller;

import com.transfermarkt.model.ClubFinancialDto;
import com.transfermarkt.model.LeagueDto;
import com.transfermarkt.model.PlayerOverview;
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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class LeagueClubController {

    private final ClubRepository clubRepo;
    private final ScoutingRepository scoutingRepo;
    private final TransferContractRepository transferContractRepo;
    private final MatchStatRepository matchStatRepo;
    private final AnalyticsRepository analyticsRepo;

    public LeagueClubController(
            ClubRepository clubRepo,
            ScoutingRepository scoutingRepo,
            TransferContractRepository transferContractRepo,
            MatchStatRepository matchStatRepo,
            AnalyticsRepository analyticsRepo
    ) {
        this.clubRepo = clubRepo;
        this.scoutingRepo = scoutingRepo;
        this.transferContractRepo = transferContractRepo;
        this.matchStatRepo = matchStatRepo;
        this.analyticsRepo = analyticsRepo;
    }

    @GetMapping("/leagues")
    public String leagues(@RequestParam(required = false) Long leagueId, Model model) {
        List<LeagueDto> allLeagues = clubRepo.findAllLeagues();
        Long activeLeagueId = leagueId;
        if (activeLeagueId == null && !allLeagues.isEmpty()) {
            activeLeagueId = allLeagues.get(0).leagueId();
        }

        LeagueDto selectedLeague = activeLeagueId != null ? clubRepo.findLeagueById(activeLeagueId) : null;
        model.addAttribute("leagues", allLeagues);
        model.addAttribute("selectedLeague", selectedLeague);
        model.addAttribute("standings", activeLeagueId != null ? clubRepo.findStandingsByLeague(activeLeagueId) : List.of());
        model.addAttribute("topScorers", activeLeagueId != null ? analyticsRepo.findTopScorersByLeague(activeLeagueId, 5) : List.of());
        model.addAttribute("topAssists", activeLeagueId != null ? analyticsRepo.findTopAssistsByLeague(activeLeagueId, 5) : List.of());
        model.addAttribute("topRated", activeLeagueId != null ? analyticsRepo.findTopRatedByLeague(activeLeagueId, 5) : List.of());
        model.addAttribute("activePage", "leagues");
        return "leagues";
    }

    @GetMapping("/clubs")
    public String clubs(Model model) {
        model.addAttribute("clubs", clubRepo.findAllClubFinancials());
        model.addAttribute("leagues", clubRepo.findAllLeagues());
        model.addAttribute("activePage", "clubs");
        return "clubs";
    }

    @GetMapping("/clubs/{id}")
    public String clubDetail(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        ClubFinancialDto club = clubRepo.findClubFinancialById(id);
        if (club == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Club #" + id + " was not found.");
            return "redirect:/clubs";
        }

        List<PlayerOverview> squad = scoutingRepo.findPlayersByClub(id);
        Map<String, List<PlayerOverview>> groupedSquad = new LinkedHashMap<>();
        groupedSquad.put("Goalkeepers", squad.stream()
                .filter(p -> "Goalkeeper".equalsIgnoreCase(p.primaryPosition())).toList());
        groupedSquad.put("Defenders", squad.stream()
                .filter(p -> p.primaryPosition() != null && p.primaryPosition().contains("Back")).toList());
        groupedSquad.put("Midfielders", squad.stream()
                .filter(p -> p.primaryPosition() != null && p.primaryPosition().contains("Midfield")).toList());
        groupedSquad.put("Forwards & Wingers", squad.stream()
                .filter(p -> p.primaryPosition() != null &&
                        (p.primaryPosition().contains("Forward") || p.primaryPosition().contains("Winger") ||
                         (!p.primaryPosition().equalsIgnoreCase("Goalkeeper") &&
                          !p.primaryPosition().contains("Back") &&
                          !p.primaryPosition().contains("Midfield"))))
                .toList());

        model.addAttribute("club", club);
        model.addAttribute("groupedSquad", groupedSquad);
        model.addAttribute("transfers", transferContractRepo.findTransfersByClub(id));
        model.addAttribute("recentMatches", matchStatRepo.findRecentMatchesByClub(id, 8));
        model.addAttribute("activePage", "clubs");
        return "club-detail";
    }
}
