package com.ledgerengine.model;

import java.time.LocalDateTime;

public record FraudAlert(
        Long id,
        Long transactionId,
        Long accountId,
        String ruleTriggered,
        String severity,
        String details,
        LocalDateTime createdAt
) {}
