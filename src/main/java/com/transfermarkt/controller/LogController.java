package com.transfermarkt.controller;

import com.transfermarkt.repository.ScoutingRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LogController {

    private static final int MAX_LOG_ROWS = 50;

    private final ScoutingRepository repository;

    public LogController(ScoutingRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/logs")
    public String auditLogs(Model model) {
        model.addAttribute("logs", repository.findLatestLogs(MAX_LOG_ROWS));
        model.addAttribute("activePage", "logs");
        return "logs";
    }
}
