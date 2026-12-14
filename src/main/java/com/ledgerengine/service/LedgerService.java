package com.ledgerengine.service;

import com.ledgerengine.dto.AccountRequest;
import com.ledgerengine.dto.TransferRequest;
import com.ledgerengine.dto.TransferResponse;
import com.ledgerengine.model.Account;
import com.ledgerengine.model.FraudAlert;
import com.ledgerengine.repository.LedgerRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {

    private final LedgerRepository repository;
    private final BigDecimal highAmountThreshold;
    private final int velocityWindowMinutes;
    private final int maxTxInWindow;

    public LedgerService(
            LedgerRepository repository,
            @Value("${ledger.fraud.high-amount-threshold:50000.00}") BigDecimal highAmountThreshold,
            @Value("${ledger.fraud.velocity-window-minutes:5}") int velocityWindowMinutes,
            @Value("${ledger.fraud.max-tx-in-window:3}") int maxTxInWindow
    ) {
        this.repository = repository;
        this.highAmountThreshold = highAmountThreshold;
        this.velocityWindowMinutes = velocityWindowMinutes;
        this.maxTxInWindow = maxTxInWindow;
    }

    @Transactional
    public Account createAccount(AccountRequest request) {
        if (repository.findAccountByNumber(request.accountNumber()).isPresent()) {
            throw new IllegalArgumentException("Account number already exists: " + request.accountNumber());
        }
        Long id = repository.createAccount(
                request.accountNumber(),
                request.ownerName(),
                request.currency(),
                request.initialDeposit()
        );
        if (request.initialDeposit().compareTo(BigDecimal.ZERO) > 0) {
            Long txId = repository.insertJournalTransaction(
                    "INIT-" + request.accountNumber() + "-" + System.currentTimeMillis(),
                    "Initial deposit",
                    request.initialDeposit(),
                    false
            );
            repository.insertJournalEntry(txId, id, "CREDIT", request.initialDeposit());
        }
        return repository.findAccountByNumber(request.accountNumber())
                .orElseThrow(() -> new IllegalStateException("Account creation failed"));
    }

    public List<Account> getAllAccounts() {
        return repository.findAllAccounts();
    }

    public List<FraudAlert> getFraudAlerts() {
        return repository.findRecentAlerts();
    }

    @Transactional
    public TransferResponse transfer(TransferRequest request) {
        if (request.sourceAccountNumber().equals(request.destinationAccountNumber())) {
            throw new IllegalArgumentException("Source and destination accounts must differ");
        }

        // Lock accounts in deterministic lexicographical order to prevent deadlocks
        String firstLock = request.sourceAccountNumber().compareTo(request.destinationAccountNumber()) < 0
                ? request.sourceAccountNumber() : request.destinationAccountNumber();
        String secondLock = firstLock.equals(request.sourceAccountNumber())
                ? request.destinationAccountNumber() : request.sourceAccountNumber();

        repository.findAccountForUpdate(firstLock)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + firstLock));
        repository.findAccountForUpdate(secondLock)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + secondLock));

        Account source = repository.findAccountByNumber(request.sourceAccountNumber())
                .orElseThrow(() -> new IllegalArgumentException("Source account not found"));
        Account dest = repository.findAccountByNumber(request.destinationAccountNumber())
                .orElseThrow(() -> new IllegalArgumentException("Destination account not found"));

        if (!"ACTIVE".equals(source.status()) || !"ACTIVE".equals(dest.status())) {
            throw new IllegalStateException("Both accounts must be ACTIVE");
        }
        if (source.balance().compareTo(request.amount()) < 0) {
            throw new IllegalArgumentException("Insufficient balance in source account");
        }

        BigDecimal newSourceBalance = source.balance().subtract(request.amount());
        BigDecimal newDestBalance = dest.balance().add(request.amount());

        repository.updateAccountBalance(source.id(), newSourceBalance);
        repository.updateAccountBalance(dest.id(), newDestBalance);

        Long txId = repository.insertJournalTransaction(
                request.referenceId(),
                request.description(),
                request.amount(),
                false
        );

        // Double-entry: DEBIT source account, CREDIT destination account
        repository.insertJournalEntry(txId, source.id(), "DEBIT", request.amount());
        repository.insertJournalEntry(txId, dest.id(), "CREDIT", request.amount());

        List<String> triggeredRules = evaluateFraudRules(txId, source.id(), request.amount());
        boolean flagged = !triggeredRules.isEmpty();
        if (flagged) {
            repository.markTransactionFlagged(txId, true);
        }

        return new TransferResponse(
                txId,
                request.referenceId(),
                request.amount(),
                flagged,
                triggeredRules,
                flagged ? "Transfer completed and flagged for review" : "Transfer completed cleanly"
        );
    }

    private List<String> evaluateFraudRules(Long txId, Long sourceAccountId, BigDecimal amount) {
        List<String> rules = new ArrayList<>();

        if (amount.compareTo(highAmountThreshold) >= 0) {
            String rule = "HIGH_VALUE_TRANSFER";
            rules.add(rule);
            repository.insertFraudAlert(
                    txId,
                    sourceAccountId,
                    rule,
                    "HIGH",
                    "Amount " + amount + " reached threshold " + highAmountThreshold
            );
        }

        LocalDateTime since = LocalDateTime.now().minusMinutes(velocityWindowMinutes);
        int recentCount = repository.countRecentDebits(sourceAccountId, since);
        if (recentCount > maxTxInWindow) {
            String rule = "HIGH_VELOCITY_DEBITS";
            rules.add(rule);
            repository.insertFraudAlert(
                    txId,
                    sourceAccountId,
                    rule,
                    "MEDIUM",
                    recentCount + " debits within last " + velocityWindowMinutes + " minutes (limit: " + maxTxInWindow + ")"
            );
        }

        return rules;
    }
}
