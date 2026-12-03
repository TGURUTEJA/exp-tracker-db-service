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
public class MonthlyBudgetDTO {
    private Long id;
    private Long categoryId;
    private Integer year;
    private Integer month;
    private BigDecimal amount;
    private BigDecimal spent;
    private BigDecimal remaining;
    private Boolean isActive;
    private Float utilizationPercentage;
}
