package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.category ORDER BY e.expenseDate DESC, e.id DESC")
    List<Expense> findAllWithCategory();

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.category WHERE e.expenseDate = :date ORDER BY e.expenseDate DESC, e.id DESC")
    List<Expense> findByDate(@Param("date") LocalDate date);

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.category WHERE YEAR(e.expenseDate) = :year AND MONTH(e.expenseDate) = :month ORDER BY e.expenseDate DESC, e.id DESC")
    List<Expense> findByYearAndMonth(@Param("year") int year, @Param("month") int month);

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.category WHERE YEAR(e.expenseDate) = :year ORDER BY e.expenseDate DESC, e.id DESC")
    List<Expense> findByYear(@Param("year") int year);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e")
    BigDecimal sumAll();

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e WHERE e.expenseDate = :date")
    BigDecimal sumByDate(@Param("date") LocalDate date);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e WHERE YEAR(e.expenseDate) = :year AND MONTH(e.expenseDate) = :month")
    BigDecimal sumByYearAndMonth(@Param("year") int year, @Param("month") int month);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e WHERE YEAR(e.expenseDate) = :year")
    BigDecimal sumByYear(@Param("year") int year);

    @Query("SELECT MONTH(e.expenseDate), COALESCE(SUM(e.amount), 0) FROM Expense e WHERE YEAR(e.expenseDate) = :year GROUP BY MONTH(e.expenseDate) ORDER BY MONTH(e.expenseDate)")
    List<Object[]> monthlyExpenseByYear(@Param("year") int year);

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.category WHERE e.expenseDate BETWEEN :start AND :end ORDER BY e.expenseDate DESC, e.id DESC")
    List<Expense> findByDateRange(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
