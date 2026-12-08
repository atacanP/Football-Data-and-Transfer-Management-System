package com.transfermarkt.controller;

import com.transfermarkt.model.ContractDto;
import com.transfermarkt.model.PageResult;
import com.transfermarkt.model.TransferDto;
import com.transfermarkt.repository.ClubRepository;
import com.transfermarkt.repository.TransferContractRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
public class TransferContractController {

    private final TransferContractRepository transferContractRepo;
    private final ClubRepository clubRepo;

    public TransferContractController(
            TransferContractRepository transferContractRepo,
            ClubRepository clubRepo
    ) {
        this.transferContractRepo = transferContractRepo;
        this.clubRepo = clubRepo;
    }

    @GetMapping("/transfers")
    public String transfers(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String contractType,
            @RequestParam(required = false) BigDecimal minFee,
            @RequestParam(required = false) Long clubId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 50);
        PageResult<TransferDto> transferPage = transferContractRepo.findTransfersPage(
                year, contractType, minFee, clubId, page, pageSize);
        List<TransferDto> transfers = transferPage.items();
        BigDecimal totalSpend = transfers.stream()
                .map(TransferDto::transferFee)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal recordFee = transfers.stream()
                .map(TransferDto::transferFee)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        long loanCount = transfers.stream()
                .filter(t -> "Loan".equalsIgnoreCase(t.contractType()))
                .count();

        model.addAttribute("transferPage", transferPage);
        model.addAttribute("transfers", transfers);
        model.addAttribute("totalSpend", totalSpend);
        model.addAttribute("recordFee", recordFee);
        model.addAttribute("loanCount", loanCount);
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("year", year);
        model.addAttribute("selectedType", contractType != null ? contractType : "");
        model.addAttribute("minFee", minFee);
        model.addAttribute("selectedClubId", clubId);
        model.addAttribute("activePage", "transfers");
        return "transfers";
    }

    @GetMapping("/contracts")
    public String contracts(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long clubId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int size,
            Model model
    ) {
        int pageSize = PageResult.sanitizeSize(size, 50);
        PageResult<ContractDto> contractPage = transferContractRepo.findContractsPage(
                status, clubId, page, pageSize);
        model.addAttribute("contractPage", contractPage);
        model.addAttribute("contracts", contractPage.items());
        model.addAttribute("clubs", clubRepo.findAllClubOptions());
        model.addAttribute("selectedStatus", status != null ? status : "");
        model.addAttribute("selectedClubId", clubId);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("sixMonthsOut", LocalDate.now().plusMonths(6));
        model.addAttribute("activePage", "contracts");
        return "contracts";
    }

    @GetMapping("/agents")
    public String agents(Model model) {
        model.addAttribute("agents", transferContractRepo.findAllAgents());
        model.addAttribute("activePage", "contracts");
        return "agents";
    }
}
