package com.ledgerengine.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Account(
        Long id,
        String accountNumber,
        String ownerName,
        String currency,
        BigDecimal balance,
        String status,
        LocalDateTime createdAt
) {}
