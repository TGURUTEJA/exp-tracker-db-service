package com.expenses_traker.db_service.Service;

import com.expenses_traker.db_service.Entity.Budget;
import com.expenses_traker.db_service.Entity.CategoryEntity;
import com.expenses_traker.db_service.Repository.BudgetRepo;
import com.expenses_traker.db_service.Repository.CategoryRepo;
import com.expenses_traker.db_service.pojo.BudgetPojo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    @Mock
    private BudgetRepo budgetRepo;

    @Mock
    private CategoryRepo categoryRepo;

    private BudgetService budgetService;

    @BeforeEach
    void setUp() {
        budgetService = new BudgetService(budgetRepo, categoryRepo);
    }

    @Test
    void createBudget_rejectsCategoryThatAlreadyHasBudget() {
        BudgetPojo pojo = new BudgetPojo();
        pojo.setUserId("user123");
        pojo.setCategoryId(5L);
        pojo.setYear(2026);
        pojo.setMonth(4);
        pojo.setAmount(BigDecimal.valueOf(1000));

        CategoryEntity category = new CategoryEntity();
        category.setId(5L);
        category.setUserId("user123");
        category.setBudgetId(10L);
        when(categoryRepo.findByIdAndUserId(5L, "user123")).thenReturn(Mono.just(category));

        StepVerifier.create(budgetService.createBudget(pojo))
                .expectErrorMessage("Category already has a budget. Use update to modify it.")
                .verify();
    }

    @Test
    void createBudget_rejectsCategoryNotOwnedByUser() {
        BudgetPojo pojo = new BudgetPojo();
        pojo.setUserId("user123");
        pojo.setCategoryId(5L);
        pojo.setYear(2026);
        pojo.setMonth(4);
        pojo.setAmount(BigDecimal.valueOf(1000));

        when(categoryRepo.findByIdAndUserId(5L, "user123")).thenReturn(Mono.empty());

        StepVerifier.create(budgetService.createBudget(pojo))
                .expectErrorMessage("Category not found")
                .verify();
    }

    @Test
    void createBudget_savesBudgetAndLinksCategoryWhenValid() {
        BudgetPojo pojo = new BudgetPojo();
        pojo.setUserId("user123");
        pojo.setCategoryId(5L);
        pojo.setYear(2026);
        pojo.setMonth(4);
        pojo.setAmount(BigDecimal.valueOf(1000));

        CategoryEntity category = new CategoryEntity();
        category.setId(5L);
        category.setUserId("user123");
        category.setType("NEED");
        when(categoryRepo.findByIdAndUserId(5L, "user123")).thenReturn(Mono.just(category));

        when(budgetRepo.save(any(Budget.class))).thenAnswer(invocation -> {
            Budget budget = invocation.getArgument(0);
            budget.setId(1L);
            return Mono.just(budget);
        });
        when(categoryRepo.save(category)).thenReturn(Mono.just(category));

        StepVerifier.create(budgetService.createBudget(pojo))
                .assertNext(budget -> {
                    assertEquals(1L, budget.getId());
                    assertEquals("user123", budget.getUserId());
                    assertEquals("NEED", budget.getType());
                })
                .verifyComplete();

        assertEquals(1L, category.getBudgetId());
        verify(categoryRepo).save(category);
    }

    @Test
    void updateBudget_rejectsInvalidMonth() {
        BudgetPojo pojo = new BudgetPojo();
        pojo.setMonth(13);

        Budget existing = new Budget();
        existing.setId(1L);
        existing.setUserId("user123");
        existing.setCategoryId(5L);
        existing.setYear(2026);
        existing.setMonth(4);
        existing.setAmount(BigDecimal.valueOf(1000));

        when(budgetRepo.findById(1L)).thenReturn(Mono.just(existing));

        StepVerifier.create(budgetService.updateBudget(1L, "user123", pojo))
                .expectErrorMessage("Month must be between 1 and 12")
                .verify();
    }
}
