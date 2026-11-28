package com.nortcali.api.dto.response;

import java.math.BigDecimal;

/** dayOfWeek: 0 = domingo … 6 = sábado. goalAmount null = sin meta; 0 = cerrado. */
public record SalesGoalResponse(Integer dayOfWeek, BigDecimal goalAmount) {}
