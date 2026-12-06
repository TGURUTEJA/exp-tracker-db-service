package com.expenses_traker.db_service.Service;

import com.expenses_traker.db_service.Entity.Budget;
import com.expenses_traker.db_service.Entity.CategoryEntity;
import com.expenses_traker.db_service.Exception.AppException;
import com.expenses_traker.db_service.Exception.ErrorCode;
import com.expenses_traker.db_service.Repository.BudgetRepo;
import com.expenses_traker.db_service.Repository.CategoryRepo;
import com.expenses_traker.db_service.pojo.APIResponse;
import com.expenses_traker.db_service.pojo.BudgetUtilizationDTO;
import com.expenses_traker.db_service.pojo.CategoryBudgetDTO;
import com.expenses_traker.db_service.pojo.CategoryBudgetInput;
import com.expenses_traker.db_service.pojo.InitialBudgetInput;
import com.expenses_traker.db_service.pojo.MonthlyBudgetDTO;
import com.expenses_traker.db_service.util.ResponseHealper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryBudgetService {

    private final CategoryRepo categoryRepo;
    private final BudgetRepo budgetRepo;
    private final ResponseHealper responseHealper;

    private static final Set<String> ALLOWED_TYPES = Set.of("INCOME", "EXPENSE");

    /**
     * Fetch categories by userId and combine with their budgets.
     * Optionally filter budgets by year and month.
     */
    public Mono<APIResponse<List<CategoryBudgetDTO>>> getCategoriesWithBudgets(String userId, Integer year, Integer month) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }

        return categoryRepo.findByUserId(userId)
                .flatMap(category -> fetchCategoryWithBudgets(category, year, month))
                .collectList()
                .flatMap(results -> {
                    List<CategoryBudgetDTO> dtos = results.stream()
                            .map(this::toCategoryBudgetDTO)
                            .toList();
                    if (dtos.isEmpty()) {
                        return Mono.just(responseHealper.buildErrorResponse(dtos, "No categories found for this user"));
                    }
                    return Mono.just(responseHealper.buildSuccessResponse(dtos, "Categories retrieved successfully"));
                })
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to retrieve categories: " + e.getMessage())));
    }

    /**
     * Get a single category with all its budgets.
     */
    public Mono<APIResponse<CategoryBudgetDTO>> getCategoryBudget(String userId, Long categoryId) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (categoryId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category ID cannot be null"));
        }

        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(category -> fetchCategoryWithBudgets(category, null, null))
                .map(this::toCategoryBudgetDTO)
                .map(dto -> responseHealper.buildSuccessResponse(dto, "Category retrieved successfully"))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to retrieve category: " + e.getMessage())));
    }

    /**
     * Create a new category with an optional initial budget.
     */
    public Mono<APIResponse<CategoryBudgetDTO>> createCategoryWithBudget(String userId, CategoryBudgetInput input) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (input == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category input cannot be null"));
        }

        String name = safeTrim(input.getName());
        String type = normalizeType(input.getType());

        if (name == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category name cannot be null or empty"));
        }
        if (type == null || !isValidType(type)) {
            return Mono.just(responseHealper.buildErrorResponse("Invalid category type. Must be INCOME or EXPENSE"));
        }

        CategoryEntity category = new CategoryEntity();
        category.setUserId(userId);
        category.setName(name);
        category.setType(type);
        category.setIcon(input.getIcon());
        category.setColor(input.getColor());
        category.setDefaultBudgetAmount(input.getDefaultBudgetAmount());

        return categoryRepo.save(category)
                .flatMap(savedCategory -> {
                    if (input.getInitialBudget() != null) {
                        return createInitialBudget(userId, savedCategory.getId(), input.getInitialBudget())
                                .thenReturn(savedCategory);
                    }
                    return Mono.just(savedCategory);
                })
                .flatMap(savedCategory -> fetchCategoryWithBudgets(savedCategory, null, null))
                .map(this::toCategoryBudgetDTO)
                .map(dto -> responseHealper.buildSuccessResponse(dto, "Category created successfully"))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to create category: " + e.getMessage())));
    }

    /**
     * Update an existing category.
     */
    public Mono<APIResponse<CategoryBudgetDTO>> updateCategoryBudget(String userId, Long categoryId, CategoryBudgetInput input) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (categoryId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category ID cannot be null"));
        }
        if (input == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category input cannot be null"));
        }

        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(existing -> {
                    String name = input.getName() != null ? safeTrim(input.getName()) : null;
                    String type = input.getType() != null ? normalizeType(input.getType()) : null;

                    if (input.getName() != null && name == null) {
                        return Mono.error(new AppException(ErrorCode.INVALID_INPUT, "Category name cannot be empty"));
                    }
                    if (type != null && !isValidType(type)) {
                        return Mono.error(new AppException(ErrorCode.INVALID_INPUT, "Invalid category type"));
                    }

                    if (name != null) existing.setName(name);
                    if (type != null) existing.setType(type);
                    if (input.getIcon() != null) existing.setIcon(input.getIcon());
                    if (input.getColor() != null) existing.setColor(input.getColor());
                    if (input.getDefaultBudgetAmount() != null) existing.setDefaultBudgetAmount(input.getDefaultBudgetAmount());

                    return categoryRepo.save(existing);
                })
                .flatMap(updatedCategory -> fetchCategoryWithBudgets(updatedCategory, null, null))
                .map(this::toCategoryBudgetDTO)
                .map(dto -> responseHealper.buildSuccessResponse(dto, "Category updated successfully"))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to update category: " + e.getMessage())));
    }

    /**
     * Delete a category and its associated budgets (cascading via FK).
     */
    public Mono<APIResponse<Boolean>> deleteCategoryBudget(String userId, Long categoryId) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (categoryId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category ID cannot be null"));
        }

        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(category -> categoryRepo.delete(category).thenReturn(responseHealper.buildSuccessResponse(true, "Category deleted successfully")))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to delete category: " + e.getMessage())));
    }

    /**
     * Create a new monthly budget for a category.
     */
    public Mono<APIResponse<MonthlyBudgetDTO>> setMonthlyBudget(String userId, Long categoryId, int year, int month, BigDecimal amount) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (categoryId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Category ID cannot be null"));
        }
        if (month < 1 || month > 12) {
            return Mono.just(responseHealper.buildErrorResponse("Month must be between 1 and 12"));
        }
        if (amount == null) {
            return Mono.just(responseHealper.buildErrorResponse("Amount cannot be null"));
        }

        return doSetMonthlyBudget(userId, categoryId, year, month, amount)
                .map(this::toMonthlyBudgetDTO)
                .map(dto -> responseHealper.buildSuccessResponse(dto, "Monthly budget set successfully"))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to set monthly budget: " + e.getMessage())));
    }

    /**
     * Update an existing monthly budget's amount.
     */
    public Mono<APIResponse<MonthlyBudgetDTO>> updateMonthlyBudget(String userId, Long budgetId, BigDecimal amount) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (budgetId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Budget ID cannot be null"));
        }
        if (amount == null) {
            return Mono.just(responseHealper.buildErrorResponse("Amount cannot be null"));
        }

        return budgetRepo.findById(budgetId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget not found")))
                .flatMap(existing -> {
                    if (!existing.getUserId().equals(userId)) {
                        return Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget does not belong to this user"));
                    }

                    existing.setAmount(amount);
                    existing.setUpdatedAt(LocalDateTime.now());
                    return budgetRepo.save(existing);
                })
                .map(this::toMonthlyBudgetDTO)
                .map(dto -> responseHealper.buildSuccessResponse(dto, "Monthly budget updated successfully"))
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to update monthly budget: " + e.getMessage())));
    }

    /**
     * Remove a monthly budget by ID.
     */
    public Mono<APIResponse<Boolean>> removeMonthlyBudget(String userId, Long budgetId) {
        if (userId == null) {
            return Mono.just(responseHealper.buildErrorResponse("User ID cannot be null"));
        }
        if (budgetId == null) {
            return Mono.just(responseHealper.buildErrorResponse("Budget ID cannot be null"));
        }

        return budgetRepo.findById(budgetId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget not found")))
                .flatMap(existing -> {
                    if (!existing.getUserId().equals(userId)) {
                        return Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget does not belong to this user"));
                    }
                    return budgetRepo.delete(existing).thenReturn(responseHealper.buildSuccessResponse(true, "Monthly budget removed successfully"));
                })
                .onErrorResume(e -> Mono.just(responseHealper.buildErrorResponse("Failed to remove monthly budget: " + e.getMessage())));
    }

    // Helper methods

    private Mono<CategoryBudgetResult> fetchCategoryWithBudgets(CategoryEntity category, Integer year, Integer month) {
        return budgetRepo.findByUserId(category.getUserId())
                .filter(budget -> budget.getCategoryId().equals(category.getId()))
                .filter(budget -> year == null || budget.getYear().equals(year))
                .filter(budget -> month == null || budget.getMonth().equals(month))
                .collectList()
                .map(budgets -> new CategoryBudgetResult(category, budgets));
    }

    private Mono<Budget> createInitialBudget(String userId, Long categoryId, InitialBudgetInput input) {
        if (input.getYear() == null || input.getMonth() == null || input.getAmount() == null) {
            return Mono.error(new AppException(ErrorCode.INVALID_INPUT, "Initial budget must have year, month, and amount"));
        }
        // Create budget directly without wrapping in APIResponse for internal use
        return doSetMonthlyBudget(userId, categoryId, input.getYear(), input.getMonth(), input.getAmount());
    }

    private Mono<Budget> doSetMonthlyBudget(String userId, Long categoryId, int year, int month, BigDecimal amount) {
        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(category -> budgetRepo.existsByUserIdAndCategoryIdAndYearAndMonth(userId, categoryId, year, month)
                        .flatMap(exists -> {
                            if (exists) {
                                return Mono.error(new AppException(ErrorCode.RESOURCE_ALREADY_EXISTS,
                                        "Budget already exists for this category and period"));
                            }

                            Budget budget = new Budget();
                            budget.setUserId(userId);
                            budget.setCategoryId(categoryId);
                            budget.setYear(year);
                            budget.setMonth(month);
                            budget.setAmount(amount);
                            budget.setIsActive(true);
                            budget.setRecurrence("monthly");
                            budget.setType(category.getType());

                            LocalDateTime now = LocalDateTime.now();
                            budget.setCreatedAt(now);
                            budget.setUpdatedAt(now);

                            return budgetRepo.save(budget);
                        }));
    }

    private static String safeTrim(String v) {
        if (v == null) return null;
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    private static String normalizeType(String type) {
        String t = safeTrim(type);
        return t == null ? null : t.toUpperCase();
    }

    private static boolean isValidType(String type) {
        return ALLOWED_TYPES.contains(type);
    }

    // Result record for category with budgets
    public record CategoryBudgetResult(CategoryEntity category, List<Budget> budgets) {}

    // Mapper methods

    private CategoryBudgetDTO toCategoryBudgetDTO(CategoryBudgetResult result) {
        CategoryEntity category = result.category();
        List<Budget> budgets = result.budgets();

        // Calculate budget utilization
        BigDecimal totalBudgeted = budgets.stream()
                .map(b -> b.getAmount() != null ? b.getAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSpent = BigDecimal.ZERO; // Placeholder
        Float avgUtilization = totalBudgeted.compareTo(BigDecimal.ZERO) > 0
                ? totalSpent.divide(totalBudgeted, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100")).floatValue()
                : 0f;

        // Build MonthlyBudgetDTO list
        List<MonthlyBudgetDTO> monthlyBudgets = budgets.stream()
                .map(this::toMonthlyBudgetDTO)
                .toList();

        // Determine current budget (latest or current month)
        MonthlyBudgetDTO currentBudget = monthlyBudgets.isEmpty() ? null : monthlyBudgets.get(monthlyBudgets.size() - 1);

        // Build BudgetUtilizationDTO
        BudgetUtilizationDTO budgetUtilization = BudgetUtilizationDTO.builder()
                .totalBudgeted(totalBudgeted)
                .totalSpent(totalSpent)
                .averageUtilization(avgUtilization)
                .build();

        return CategoryBudgetDTO.builder()
                .id(category.getId())
                .userId(category.getUserId())
                .name(category.getName())
                .type(category.getType())
                .icon(category.getIcon() != null ? category.getIcon() : "")
                .color(category.getColor() != null ? category.getColor() : "")
                .defaultBudgetAmount(category.getDefaultBudgetAmount() != null ? category.getDefaultBudgetAmount() : BigDecimal.ZERO)
                .budgets(monthlyBudgets)
                .currentBudget(currentBudget)
                .budgetUtilization(budgetUtilization)
                .build();
    }

    private MonthlyBudgetDTO toMonthlyBudgetDTO(Budget budget) {
        BigDecimal spent = BigDecimal.ZERO; // Placeholder
        BigDecimal remaining = budget.getAmount().subtract(spent);
        Float utilization = budget.getAmount().compareTo(BigDecimal.ZERO) > 0
                ? spent.divide(budget.getAmount(), 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100")).floatValue()
                : 0f;

        return MonthlyBudgetDTO.builder()
                .id(budget.getId())
                .categoryId(budget.getCategoryId())
                .year(budget.getYear())
                .month(budget.getMonth())
                .amount(budget.getAmount())
                .spent(spent)
                .remaining(remaining)
                .isActive(budget.getIsActive() != null ? budget.getIsActive() : true)
                .utilizationPercentage(utilization)
                .build();
    }
}
