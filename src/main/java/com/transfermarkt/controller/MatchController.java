package com.transfermarkt.controller;

import com.transfermarkt.model.MatchDto;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.repository.ClubRepository;
import com.transfermarkt.repository.MatchStatRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MatchController {

    private final MatchStatRepository matchStatRepo;
    private final ClubRepository clubRepo;

    public MatchController(
            MatchStatRepository matchStatRepo,
            ClubRepository clubRepo
    ) {
        this.matchStatRepo = matchStatRepo;
        this.clubRepo = clubRepo;
    }

    @GetMapping("/matches")
    public String matches(
            @RequestParam(required = false) Long leagueId,
            @RequestParam(required = false) Long clubId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 50);
        PageResult<MatchDto> matchPage = matchStatRepo.findMatchesPage(leagueId, clubId, page, pageSize);
        model.addAttribute("matchPage", matchPage);
        model.addAttribute("matches", matchPage.items());
        model.addAttribute("leagues", clubRepo.findAllLeagues());
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("selectedLeagueId", leagueId);
        model.addAttribute("selectedClubId", clubId);
        model.addAttribute("activePage", "matches");
        return "matches";
    }

    @GetMapping("/matches/{id}")
    public String matchDetail(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        MatchDto match = matchStatRepo.findMatchById(id);
        if (match == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Match #" + id + " was not found.");
            return "redirect:/matches";
        }
        model.addAttribute("match", match);
        model.addAttribute("stats", matchStatRepo.findStatsByMatch(id));
        model.addAttribute("activePage", "matches");
        return "match-detail";
    }
}
