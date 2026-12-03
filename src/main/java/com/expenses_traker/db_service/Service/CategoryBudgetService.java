package com.expenses_traker.db_service.Service;

import com.expenses_traker.db_service.Entity.Budget;
import com.expenses_traker.db_service.Entity.CategoryEntity;
import com.expenses_traker.db_service.Exception.AppException;
import com.expenses_traker.db_service.Exception.ErrorCode;
import com.expenses_traker.db_service.Repository.BudgetRepo;
import com.expenses_traker.db_service.Repository.CategoryRepo;
import com.expenses_traker.db_service.pojo.CategoryBudgetInput;
import com.expenses_traker.db_service.pojo.InitialBudgetInput;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryBudgetService {

    private final CategoryRepo categoryRepo;
    private final BudgetRepo budgetRepo;

    private static final Set<String> ALLOWED_TYPES = Set.of("INCOME", "EXPENSE");

    /**
     * Fetch categories by userId and combine with their budgets.
     * Optionally filter budgets by year and month.
     */
    public Mono<List<CategoryBudgetResult>> getCategoriesWithBudgets(String userId, Integer year, Integer month) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }

        return categoryRepo.findByUserId(userId)
                .flatMap(category -> fetchCategoryWithBudgets(category, year, month))
                .collectList();
    }

    /**
     * Get a single category with all its budgets.
     */
    public Mono<CategoryBudgetResult> getCategoryBudget(String userId, Long categoryId) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (categoryId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category ID cannot be null");
        }

        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(category -> fetchCategoryWithBudgets(category, null, null));
    }

    /**
     * Create a new category with an optional initial budget.
     */
    public Mono<CategoryBudgetResult> createCategoryWithBudget(String userId, CategoryBudgetInput input) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (input == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category input cannot be null");
        }

        String name = safeTrim(input.getName());
        String type = normalizeType(input.getType());

        if (name == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category name cannot be null or empty");
        }
        if (type == null || !isValidType(type)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Invalid category type. Must be INCOME or EXPENSE");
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
                .flatMap(savedCategory -> fetchCategoryWithBudgets(savedCategory, null, null));
    }

    /**
     * Update an existing category.
     */
    public Mono<CategoryBudgetResult> updateCategoryBudget(String userId, Long categoryId, CategoryBudgetInput input) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (categoryId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category ID cannot be null");
        }
        if (input == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category input cannot be null");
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
                .flatMap(updatedCategory -> fetchCategoryWithBudgets(updatedCategory, null, null));
    }

    /**
     * Delete a category and its associated budgets (cascading via FK).
     */
    public Mono<Boolean> deleteCategoryBudget(String userId, Long categoryId) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (categoryId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category ID cannot be null");
        }

        return categoryRepo.findByIdAndUserId(categoryId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Category not found")))
                .flatMap(category -> categoryRepo.delete(category).thenReturn(true));
    }

    /**
     * Create a new monthly budget for a category.
     */
    public Mono<Budget> setMonthlyBudget(String userId, Long categoryId, int year, int month, BigDecimal amount) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (categoryId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Category ID cannot be null");
        }
        if (month < 1 || month > 12) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Month must be between 1 and 12");
        }
        if (amount == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Amount cannot be null");
        }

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

    /**
     * Update an existing monthly budget's amount.
     */
    public Mono<Budget> updateMonthlyBudget(String userId, Long budgetId, BigDecimal amount) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (budgetId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Budget ID cannot be null");
        }
        if (amount == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Amount cannot be null");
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
                });
    }

    /**
     * Remove a monthly budget by ID.
     */
    public Mono<Boolean> removeMonthlyBudget(String userId, Long budgetId) {
        if (userId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "User ID cannot be null");
        }
        if (budgetId == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Budget ID cannot be null");
        }

        return budgetRepo.findById(budgetId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget not found")))
                .flatMap(existing -> {
                    if (!existing.getUserId().equals(userId)) {
                        return Mono.error(new AppException(ErrorCode.INVALID_REFERENCE, "Budget does not belong to this user"));
                    }
                    return budgetRepo.delete(existing).thenReturn(true);
                });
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
        return setMonthlyBudget(userId, categoryId, input.getYear(), input.getMonth(), input.getAmount());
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
}
