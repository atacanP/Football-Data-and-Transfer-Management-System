package com.transfermarkt.service;

import com.transfermarkt.model.ContractDto;
import com.transfermarkt.model.PlayerOverview;
import com.transfermarkt.repository.ClubRepository;
import com.transfermarkt.repository.ScoutingRepository;
import com.transfermarkt.repository.TransferContractRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.Objects;

@Service
public class TransferContractService {

    private final ScoutingRepository scoutingRepo;
    private final ClubRepository clubRepo;
    private final TransferContractRepository transferContractRepo;

    public TransferContractService(
            ScoutingRepository scoutingRepo,
            ClubRepository clubRepo,
            TransferContractRepository transferContractRepo
    ) {
        this.scoutingRepo = scoutingRepo;
        this.clubRepo = clubRepo;
        this.transferContractRepo = transferContractRepo;
    }

    @Transactional
    public void executeTransfer(
            Long playerId,
            Long toClubId,
            Long agentId,
            BigDecimal transferFee,
            LocalDate transferDate,
            String contractType,
            LocalDate newEndDate,
            BigDecimal weeklySalary,
            BigDecimal buyoutClause
    ) {
        PlayerOverview player = scoutingRepo.findPlayerById(playerId);
        if (player == null) {
            throw new IllegalArgumentException("Player #" + playerId + " not found.");
        }

        Long fromClubId = player.clubId();
        if (Objects.equals(fromClubId, toClubId)) {
            throw new IllegalArgumentException("Destination club must differ from the player's current club.");
        }

        if (player.dateOfBirth() != null && transferDate != null) {
            int ageAtTransfer = Period.between(player.dateOfBirth(), transferDate).getYears();
            if (ageAtTransfer < 15) {
                throw new IllegalArgumentException("Player must be at least 15 years old at transfer date (trg_check_contract_age).");
            }
        }

        BigDecimal fee = transferFee != null ? transferFee : BigDecimal.ZERO;
        if (fee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Transfer fee cannot be negative.");
        }
        if ("Free Transfer".equalsIgnoreCase(contractType)) {
            fee = BigDecimal.ZERO;
        }

        if (toClubId != null && fee.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal buyerBudget = clubRepo.findClubBudget(toClubId);
            if (buyerBudget == null || buyerBudget.compareTo(fee) < 0) {
                throw new IllegalArgumentException("Destination club has insufficient transfer budget (€" + buyerBudget + " < €" + fee + ").");
            }
        }

        // 1. Terminate any existing active contracts
        transferContractRepo.updateActiveContractsStatusForPlayer(playerId, "Terminated");

        // 2. Record transfer
        transferContractRepo.insertTransfer(playerId, fromClubId, toClubId, fee, transferDate, contractType);

        // 3. Insert new Active contract if joining a club
        if (toClubId != null) {
            if (newEndDate == null || !newEndDate.isAfter(transferDate)) {
                throw new IllegalArgumentException("New contract end date must be after the transfer date.");
            }
            transferContractRepo.insertContract(
                    playerId,
                    toClubId,
                    agentId,
                    transferDate,
                    newEndDate,
                    weeklySalary != null ? weeklySalary : BigDecimal.ZERO,
                    buyoutClause,
                    "Active"
            );
        }

        // 4. Update player's current club
        scoutingRepo.updatePlayerClub(playerId, toClubId);

        // 5. Adjust club budgets
        if (fee.compareTo(BigDecimal.ZERO) > 0) {
            if (toClubId != null) {
                clubRepo.adjustClubBudget(toClubId, fee.negate());
            }
            if (fromClubId != null) {
                clubRepo.adjustClubBudget(fromClubId, fee);
            }
        }
    }

    @Transactional
    public void renewContract(
            Long playerId,
            Long clubId,
            Long agentId,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal weeklySalary,
            BigDecimal buyoutClause
    ) {
        if (endDate == null || startDate == null || !endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("Contract end date must be after start date.");
        }
        transferContractRepo.updateActiveContractsStatusForPlayer(playerId, "Renewed");
        transferContractRepo.insertContract(
                playerId,
                clubId,
                agentId,
                startDate,
                endDate,
                weeklySalary,
                buyoutClause,
                "Active"
        );
        scoutingRepo.updatePlayerClub(playerId, clubId);
    }

    @Transactional
    public void terminateContract(Long contractId) {
        ContractDto contract = transferContractRepo.findContractById(contractId);
        if (contract == null) {
            throw new IllegalArgumentException("Contract #" + contractId + " not found.");
        }
        transferContractRepo.updateContractStatus(contractId, "Terminated");
        scoutingRepo.updatePlayerClub(contract.playerId(), null);
    }
}
