package com.executionservice.service.impl;

import com.executionservice.dto.UserCreditsDto;
import com.executionservice.entity.UserCreditWallet;
import com.executionservice.exception.ExecutionQuotaExceededException;
import com.executionservice.repository.UserCreditWalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserCreditWalletService {

    private final UserCreditWalletRepository walletRepository;

    @Value("${credits.initial-runs:50}")
    private int initialRuns;

    @Transactional
    public UserCreditWallet getOrCreateWallet(Integer userId) {
        return walletRepository.findByUserId(userId)
                .orElseGet(() -> createWallet(userId));
    }

    @Transactional
    public UserCreditsDto getCredits(Integer userId) {
        UserCreditWallet wallet = getOrCreateWallet(userId);
        return toDto(wallet);
    }

    @Transactional
    public UserCreditWallet consumeRuns(Integer userId, int runs) {
        if (runs <= 0) {
            throw new IllegalArgumentException("Runs to consume must be greater than zero");
        }

        getOrCreateWallet(userId);
        int updated = walletRepository.consumeRunsAtomically(userId, runs, LocalDateTime.now());
        if (updated == 0) {
            throw new ExecutionQuotaExceededException("No runs remaining. Please buy a plan to continue.");
        }
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Wallet missing after deduction"));
    }

    @Transactional
    public UserCreditWallet addRuns(Integer userId, int runs) {
        if (runs <= 0) {
            throw new IllegalArgumentException("Runs to add must be greater than zero");
        }

        getOrCreateWallet(userId);
        int updated = walletRepository.addRunsAtomically(userId, runs, LocalDateTime.now());
        if (updated == 0) {
            throw new IllegalStateException("Unable to add runs to wallet");
        }
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Wallet missing after credit addition"));
    }

    @Transactional
    public UserCreditWallet createWallet(Integer userId) {
        try {
            return walletRepository.saveAndFlush(UserCreditWallet.builder()
                    .userId(userId)
                    .credits(initialRuns)
                    .runsRemaining(initialRuns)
                    .totalRunsPurchased(initialRuns)
                    .totalRunsUsed(0)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            log.debug("Wallet already created concurrently for user {}", userId);
            return walletRepository.findByUserId(userId)
                    .orElseThrow(() -> ex);
        }
    }

    public UserCreditsDto toDto(UserCreditWallet wallet) {
        return UserCreditsDto.builder()
                .userId(wallet.getUserId())
                .credits(wallet.getCredits())
                .runsRemaining(wallet.getRunsRemaining())
                .totalRunsPurchased(wallet.getTotalRunsPurchased())
                .totalRunsUsed(wallet.getTotalRunsUsed())
                .canRun(wallet.getRunsRemaining() > 0 && wallet.getCredits() > 0)
                .build();
    }
}
