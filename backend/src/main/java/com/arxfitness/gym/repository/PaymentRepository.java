package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query("SELECT p FROM Payment p JOIN FETCH p.member JOIN FETCH p.membership ORDER BY p.paymentDate DESC, p.id DESC")
    List<Payment> findAllWithDetails();

    @Query("SELECT p FROM Payment p JOIN FETCH p.member JOIN FETCH p.membership WHERE p.member.id = :memberId ORDER BY p.paymentDate DESC, p.id DESC")
    List<Payment> findByMemberId(@Param("memberId") Long memberId);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.paymentDate = :date")
    BigDecimal sumByDate(@Param("date") LocalDate date);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE YEAR(p.paymentDate) = :year AND MONTH(p.paymentDate) = :month")
    BigDecimal sumByYearAndMonth(@Param("year") int year, @Param("month") int month);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE YEAR(p.paymentDate) = :year")
    BigDecimal sumByYear(@Param("year") int year);

    @Query("SELECT MONTH(p.paymentDate), COALESCE(SUM(p.amount), 0) FROM Payment p WHERE YEAR(p.paymentDate) = :year GROUP BY MONTH(p.paymentDate) ORDER BY MONTH(p.paymentDate)")
    List<Object[]> monthlyRevenueByYear(@Param("year") int year);

    @Query("SELECT p FROM Payment p JOIN FETCH p.member JOIN FETCH p.membership WHERE p.paymentDate BETWEEN :start AND :end ORDER BY p.paymentDate DESC, p.id DESC")
    List<Payment> findByDateRange(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
