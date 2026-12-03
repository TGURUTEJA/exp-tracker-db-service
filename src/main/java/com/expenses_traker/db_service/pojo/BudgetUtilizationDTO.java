package com.expenses_traker.db_service.pojo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BudgetUtilizationDTO {
    private BigDecimal totalBudgeted;
    private BigDecimal totalSpent;
    private Float averageUtilization;
}
