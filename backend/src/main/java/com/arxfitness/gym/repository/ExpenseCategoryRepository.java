package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.ExpenseCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, Long> {
    List<ExpenseCategory> findAllByOrderByNameAsc();
    boolean existsByNameIgnoreCase(String name);
}

