package com.expenses_traker.db_service.pojo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class InitialBudgetInput {
    private Integer year;
    private Integer month;
    private BigDecimal amount;
}
