package com.transfermarkt.controller;

import com.transfermarkt.model.NewPlayerForm;
import com.transfermarkt.repository.ScoutingRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
public class PlayerController {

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

    private final ScoutingRepository repository;

    public PlayerController(ScoutingRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/")
    public String dashboard(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String position,
            Model model
    ) {
        model.addAttribute("players", repository.findPlayers(search, position));
        model.addAttribute("kpis", repository.fetchDashboardKpis());
        model.addAttribute("positions", repository.findDistinctPositions());
        model.addAttribute("search", search != null ? search : "");
        model.addAttribute("selectedPosition", position != null ? position : "");
        model.addAttribute("activePage", "directory");
        return "index";
    }

    @GetMapping("/players/manage")
    public String managePlayers(Model model) {
        if (!model.containsAttribute("newPlayerForm")) {
            model.addAttribute("newPlayerForm", new NewPlayerForm());
        }
        model.addAttribute("clubs", repository.findAllClubs());
        model.addAttribute("players", repository.findPlayers(null, null));
        model.addAttribute("defaultPositions", DEFAULT_POSITIONS);
        model.addAttribute("availabilityStatuses", AVAILABILITY_STATUSES);
        model.addAttribute("activePage", "manage");
        return "manage-players";
    }

    @PostMapping("/players/manage/add")
    public String addPlayer(
            @ModelAttribute("newPlayerForm") NewPlayerForm form,
            RedirectAttributes redirectAttributes
    ) {
        try {
            repository.insertPlayer(form);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Added " + form.getFirstName() + " " + form.getLastName() + " to the scouting database."
            );
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "Failed to insert player: " + ex.getMostSpecificCause().getMessage()
            );
            redirectAttributes.addFlashAttribute("newPlayerForm", form);
        }
        return "redirect:/players/manage";
    }

    @PostMapping("/players/manage/update")
    public String updatePlayer(
            @RequestParam Long playerId,
            @RequestParam BigDecimal currentMarketValue,
            @RequestParam String availabilityStatus,
            RedirectAttributes redirectAttributes
    ) {
        try {
            int updated = repository.updatePlayerValuationAndStatus(playerId, currentMarketValue, availabilityStatus);
            if (updated > 0) {
                redirectAttributes.addFlashAttribute(
                        "successMessage",
                        "Updated player #" + playerId + " market value and availability status."
                );
            } else {
                redirectAttributes.addFlashAttribute(
                        "errorMessage",
                        "No player found with ID #" + playerId + "."
                );
            }
        } catch (DataAccessException ex) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "Failed to update player #" + playerId + ": " + ex.getMostSpecificCause().getMessage()
            );
        }
        return "redirect:/players/manage";
    }
}
