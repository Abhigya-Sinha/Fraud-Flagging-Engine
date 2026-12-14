package com.ledgerengine.dto;

import java.math.BigDecimal;
import java.util.List;

public record TransferResponse(
        Long transactionId,
        String referenceId,
        BigDecimal amount,
        boolean flagged,
        List<String> triggeredRules,
        String message
) {}
