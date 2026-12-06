package com.expenses_traker.db_service.GraphQLReslover;

import com.expenses_traker.db_service.Service.CategoryBudgetService;
import com.expenses_traker.db_service.pojo.APIResponse;
import com.expenses_traker.db_service.pojo.CategoryBudgetDTO;
import com.expenses_traker.db_service.pojo.CategoryBudgetInput;
import com.expenses_traker.db_service.pojo.MonthlyBudgetDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class CategoryBudgetGraphQLController {

    private final CategoryBudgetService categoryBudgetService;

    // ===== QUERIES =====

    @QueryMapping
    public Mono<APIResponse<List<CategoryBudgetDTO>>> categoriesWithBudgets(
            @Argument String userId,
            @Argument Integer year,
            @Argument Integer month) {
        return categoryBudgetService.getCategoriesWithBudgets(userId, year, month);
    }

    @QueryMapping
    public Mono<APIResponse<CategoryBudgetDTO>> categoryBudget(
            @Argument String userId,
            @Argument Long id) {
        return categoryBudgetService.getCategoryBudget(userId, id);
    }

    // ===== MUTATIONS =====

    @MutationMapping
    public Mono<APIResponse<CategoryBudgetDTO>> createCategoryWithBudget(
            @Argument String userId,
            @Argument CategoryBudgetInput input) {
        return categoryBudgetService.createCategoryWithBudget(userId, input);
    }

    @MutationMapping
    public Mono<APIResponse<CategoryBudgetDTO>> updateCategoryBudget(
            @Argument String userId,
            @Argument Long id,
            @Argument CategoryBudgetInput input) {
        return categoryBudgetService.updateCategoryBudget(userId, id, input);
    }

    @MutationMapping
    public Mono<APIResponse<Boolean>> deleteCategoryBudget(
            @Argument String userId,
            @Argument Long id) {
        return categoryBudgetService.deleteCategoryBudget(userId, id);
    }

    @MutationMapping
    public Mono<APIResponse<MonthlyBudgetDTO>> setMonthlyBudget(
            @Argument String userId,
            @Argument Long categoryId,
            @Argument Integer year,
            @Argument Integer month,
            @Argument BigDecimal amount) {
        return categoryBudgetService.setMonthlyBudget(userId, categoryId, year, month, amount);
    }

    @MutationMapping
    public Mono<APIResponse<MonthlyBudgetDTO>> updateMonthlyBudget(
            @Argument String userId,
            @Argument Long budgetId,
            @Argument BigDecimal amount) {
        return categoryBudgetService.updateMonthlyBudget(userId, budgetId, amount);
    }

    @MutationMapping
    public Mono<APIResponse<Boolean>> removeMonthlyBudget(
            @Argument String userId,
            @Argument Long budgetId) {
        return categoryBudgetService.removeMonthlyBudget(userId, budgetId);
    }
}
