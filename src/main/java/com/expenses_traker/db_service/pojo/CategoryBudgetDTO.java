package com.expenses_traker.db_service.pojo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryBudgetDTO {
    private Long id;
    private String userId;
    private String name;
    private String type;
    private String icon;
    private String color;
    private BigDecimal defaultBudgetAmount;
    private List<MonthlyBudgetDTO> budgets;
    private MonthlyBudgetDTO currentBudget;
    private BudgetUtilizationDTO budgetUtilization;
}
