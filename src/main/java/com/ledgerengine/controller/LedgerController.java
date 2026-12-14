package com.ledgerengine.controller;

import com.ledgerengine.dto.AccountRequest;
import com.ledgerengine.dto.TransferRequest;
import com.ledgerengine.dto.TransferResponse;
import com.ledgerengine.model.Account;
import com.ledgerengine.model.FraudAlert;
import com.ledgerengine.service.LedgerService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @PostMapping("/accounts")
    public ResponseEntity<Account> createAccount(@Valid @RequestBody AccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ledgerService.createAccount(request));
    }

    @GetMapping("/accounts")
    public List<Account> getAccounts() {
        return ledgerService.getAllAccounts();
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransferResponse> transfer(@Valid @RequestBody TransferRequest request) {
        return ResponseEntity.ok(ledgerService.transfer(request));
    }

    @GetMapping("/fraud-alerts")
    public List<FraudAlert> getFraudAlerts() {
        return ledgerService.getFraudAlerts();
    }
}
