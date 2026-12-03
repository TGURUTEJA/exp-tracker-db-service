package com.expenses_traker.db_service.GraphQLReslover;

import com.expenses_traker.db_service.Entity.Budget;
import com.expenses_traker.db_service.Entity.CategoryEntity;
import com.expenses_traker.db_service.Service.CategoryBudgetService;
import com.expenses_traker.db_service.pojo.CategoryBudgetInput;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class CategoryBudgetGraphQLController {

    private final CategoryBudgetService categoryBudgetService;

    // ===== QUERIES =====

    @QueryMapping
    public Mono<List<Map<String, Object>>> categoriesWithBudgets(
            @Argument String userId,
            @Argument Integer year,
            @Argument Integer month) {
        return categoryBudgetService.getCategoriesWithBudgets(userId, year, month)
                .map(results -> results.stream()
                        .map(result -> toCategoryBudgetMap(result.category(), result.budgets()))
                        .toList());
    }

    @QueryMapping
    public Mono<Map<String, Object>> categoryBudget(
            @Argument String userId,
            @Argument Long id) {
        return categoryBudgetService.getCategoryBudget(userId, id)
                .map(result -> toCategoryBudgetMap(result.category(), result.budgets()));
    }

    // ===== MUTATIONS =====

    @MutationMapping
    public Mono<Map<String, Object>> createCategoryWithBudget(
            @Argument String userId,
            @Argument CategoryBudgetInput input) {
        return categoryBudgetService.createCategoryWithBudget(userId, input)
                .map(result -> toCategoryBudgetMap(result.category(), result.budgets()));
    }

    @MutationMapping
    public Mono<Map<String, Object>> updateCategoryBudget(
            @Argument String userId,
            @Argument Long id,
            @Argument CategoryBudgetInput input) {
        return categoryBudgetService.updateCategoryBudget(userId, id, input)
                .map(result -> toCategoryBudgetMap(result.category(), result.budgets()));
    }

    @MutationMapping
    public Mono<Boolean> deleteCategoryBudget(
            @Argument String userId,
            @Argument Long id) {
        return categoryBudgetService.deleteCategoryBudget(userId, id);
    }

    @MutationMapping
    public Mono<Map<String, Object>> setMonthlyBudget(
            @Argument String userId,
            @Argument Long categoryId,
            @Argument Integer year,
            @Argument Integer month,
            @Argument BigDecimal amount) {
        return categoryBudgetService.setMonthlyBudget(userId, categoryId, year, month, amount)
                .map(this::toMonthlyBudgetMap);
    }

    @MutationMapping
    public Mono<Map<String, Object>> updateMonthlyBudget(
            @Argument String userId,
            @Argument Long budgetId,
            @Argument BigDecimal amount) {
        return categoryBudgetService.updateMonthlyBudget(userId, budgetId, amount)
                .map(this::toMonthlyBudgetMap);
    }

    @MutationMapping
    public Mono<Boolean> removeMonthlyBudget(
            @Argument String userId,
            @Argument Long budgetId) {
        return categoryBudgetService.removeMonthlyBudget(userId, budgetId);
    }

    // ===== HELPER METHODS =====

    private Map<String, Object> toCategoryBudgetMap(CategoryEntity category, List<Budget> budgets) {
        // Calculate budget utilization
        BigDecimal totalBudgeted = budgets.stream()
                .map(b -> b.getAmount() != null ? b.getAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSpent = BigDecimal.ZERO; // Placeholder
        Float avgUtilization = totalBudgeted.compareTo(BigDecimal.ZERO) > 0
                ? totalSpent.divide(totalBudgeted, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100")).floatValue()
                : 0f;

        // Build MonthlyBudget list
        List<Map<String, Object>> monthlyBudgets = budgets.stream()
                .map(this::toMonthlyBudgetMap)
                .toList();

        // Determine current budget (latest or current month)
        Map<String, Object> currentBudget = monthlyBudgets.isEmpty() ? null : monthlyBudgets.get(monthlyBudgets.size() - 1);

        // Build BudgetUtilization
        Map<String, Object> budgetUtilization = Map.of(
                "totalBudgeted", totalBudgeted,
                "totalSpent", totalSpent,
                "averageUtilization", avgUtilization
        );

        return Map.of(
                "id", category.getId(),
                "userId", category.getUserId(),
                "name", category.getName(),
                "type", category.getType(),
                "icon", category.getIcon() != null ? category.getIcon() : "",
                "color", category.getColor() != null ? category.getColor() : "",
                "defaultBudgetAmount", category.getDefaultBudgetAmount() != null ? category.getDefaultBudgetAmount() : BigDecimal.ZERO,
                "budgets", monthlyBudgets,
                "currentBudget", currentBudget != null ? currentBudget : Map.of(),
                "budgetUtilization", budgetUtilization
        );
    }

    private Map<String, Object> toMonthlyBudgetMap(Budget budget) {
        BigDecimal spent = BigDecimal.ZERO; // Placeholder
        BigDecimal remaining = budget.getAmount().subtract(spent);
        Float utilization = budget.getAmount().compareTo(BigDecimal.ZERO) > 0
                ? spent.divide(budget.getAmount(), 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100")).floatValue()
                : 0f;

        return Map.of(
                "id", budget.getId(),
                "categoryId", budget.getCategoryId(),
                "year", budget.getYear(),
                "month", budget.getMonth(),
                "amount", budget.getAmount(),
                "spent", spent,
                "remaining", remaining,
                "isActive", budget.getIsActive() != null ? budget.getIsActive() : true,
                "utilizationPercentage", utilization
        );
    }
}
