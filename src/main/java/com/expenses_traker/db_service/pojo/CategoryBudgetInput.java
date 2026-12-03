package com.expenses_traker.db_service.pojo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CategoryBudgetInput {
    private String name;
    private String type;
    private String icon;
    private String color;
    private BigDecimal defaultBudgetAmount;
    private InitialBudgetInput initialBudget;
}
