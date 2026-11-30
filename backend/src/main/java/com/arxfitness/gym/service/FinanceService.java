package com.arxfitness.gym.service;

import com.arxfitness.gym.dto.FinanceDTOs;
import com.arxfitness.gym.exception.AppException;
import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.*;

@Service
public class FinanceService {

    @Autowired private PaymentRepository paymentRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ExpenseCategoryRepository categoryRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ActivityLogService activityLogService;

    public FinanceDTOs.DashboardStats getDashboardStats() {
        LocalDate today = LocalDate.now();
        int year = today.getYear();
        int month = today.getMonthValue();

        BigDecimal todayRev = paymentRepository.sumByDate(today);
        BigDecimal monthRev = paymentRepository.sumByYearAndMonth(year, month);
        BigDecimal yearRev  = paymentRepository.sumByYear(year);
        BigDecimal todayExp = expenseRepository.sumByDate(today);
        BigDecimal monthExp = expenseRepository.sumByYearAndMonth(year, month);
        BigDecimal yearExp  = expenseRepository.sumByYear(year);
        BigDecimal totalExp = expenseRepository.sumAll();

        long activeOnly = membershipRepository.countLatestByStatus(Membership.MembershipStatus.Active);
        long expiringSoon = membershipRepository.countLatestByStatus(Membership.MembershipStatus.Expiring_Soon);

        FinanceDTOs.DashboardStats stats = new FinanceDTOs.DashboardStats();
        stats.setTodayRevenue(todayRev);
        stats.setMonthRevenue(monthRev);
        stats.setYearRevenue(yearRev);
        stats.setTodayExpenses(todayExp);
        stats.setMonthExpenses(monthExp);
        stats.setYearExpenses(yearExp);
        stats.setTotalExpenses(totalExp);
        stats.setTodayProfit(todayRev.subtract(todayExp));
        stats.setMonthProfit(monthRev.subtract(monthExp));
        stats.setYearProfit(yearRev.subtract(yearExp));
        stats.setActiveOnlyMembers(activeOnly);
        stats.setTotalActiveMembers(activeOnly + expiringSoon);
        stats.setExpiringSoonMembers(expiringSoon);
        stats.setExpiredMembers(membershipRepository.countLatestByStatus(Membership.MembershipStatus.Expired));
        stats.setFrozenMembers(membershipRepository.countLatestByStatus(Membership.MembershipStatus.Frozen));
        stats.setCancelledMembers(membershipRepository.countLatestByStatus(Membership.MembershipStatus.Cancelled));
        stats.setUnreadNotifications(notificationRepository.countByReadFalse());
        return stats;
    }

    public List<FinanceDTOs.MonthlyChartData> getMonthlyChartData(int year) {
        Map<Integer, BigDecimal> revMap = new HashMap<>();
        Map<Integer, BigDecimal> expMap = new HashMap<>();
        for (Object[] row : paymentRepository.monthlyRevenueByYear(year)) {
            revMap.put(((Number) row[0]).intValue(), (BigDecimal) row[1]);
        }
        for (Object[] row : expenseRepository.monthlyExpenseByYear(year)) {
            expMap.put(((Number) row[0]).intValue(), (BigDecimal) row[1]);
        }
        List<FinanceDTOs.MonthlyChartData> result = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            BigDecimal rev = revMap.getOrDefault(m, BigDecimal.ZERO);
            BigDecimal exp = expMap.getOrDefault(m, BigDecimal.ZERO);
            FinanceDTOs.MonthlyChartData d = new FinanceDTOs.MonthlyChartData();
            d.setMonth(m);
            d.setMonthName(Month.of(m).name().substring(0,3));
            d.setRevenue(rev);
            d.setExpenses(exp);
            d.setProfit(rev.subtract(exp));
            result.add(d);
        }
        return result;
    }

    public List<Expense> getAllExpenses() {
        return expenseRepository.findAllWithCategory();
    }

    public List<Expense> getFilteredExpenses(String period, LocalDate date, Integer year, Integer month) {
        if ("date".equalsIgnoreCase(period) && date != null) {
            return expenseRepository.findByDate(date);
        } else if ("monthly".equalsIgnoreCase(period)) {
            int y = year != null ? year : (date != null ? date.getYear() : LocalDate.now().getYear());
            int m = month != null ? month : (date != null ? date.getMonthValue() : LocalDate.now().getMonthValue());
            return expenseRepository.findByYearAndMonth(y, m);
        } else if ("yearly".equalsIgnoreCase(period)) {
            int y = year != null ? year : (date != null ? date.getYear() : LocalDate.now().getYear());
            return expenseRepository.findByYear(y);
        }
        return expenseRepository.findAllWithCategory();
    }

    @Transactional
    public Expense addExpense(FinanceDTOs.CreateExpenseRequest req) {
        ExpenseCategory cat = categoryRepository.findById(req.getCategoryId())
            .orElseThrow(() -> new AppException("Category not found."));
        Expense expense = Expense.builder()
                .title(req.getTitle().trim())
                .category(cat)
                .categoryName(cat.getName())
                .amount(req.getAmount())
                .expenseDate(req.getExpenseDate())
                .description(req.getDescription())
                .build();
        Expense saved = expenseRepository.save(expense);
        activityLogService.log("Expense added: " + saved.getTitle(), "Expense", saved.getId(),
            "Amount: ₹" + req.getAmount());
        return saved;
    }

    @Transactional
    public Expense updateExpense(Long id, FinanceDTOs.UpdateExpenseRequest req) {
        Expense expense = expenseRepository.findById(id)
            .orElseThrow(() -> new AppException("Expense not found", HttpStatus.NOT_FOUND));
        ExpenseCategory cat = categoryRepository.findById(req.getCategoryId())
            .orElseThrow(() -> new AppException("Category not found."));
        expense.setTitle(req.getTitle().trim());
        expense.setCategory(cat);
        expense.setCategoryName(cat.getName());
        expense.setAmount(req.getAmount());
        expense.setExpenseDate(req.getExpenseDate());
        expense.setDescription(req.getDescription());
        Expense saved = expenseRepository.save(expense);
        activityLogService.log("Expense edited: " + saved.getTitle(), "Expense", id, "Amount: ₹" + req.getAmount());
        return saved;
    }

    @Transactional
    public void deleteExpense(Long id) {
        Expense e = expenseRepository.findById(id)
            .orElseThrow(() -> new AppException("Expense not found", HttpStatus.NOT_FOUND));
        expenseRepository.deleteById(id);
        activityLogService.log("Expense deleted: " + e.getTitle(), "Expense", id, null);
    }

    public List<Payment> getAllPayments() {
        return paymentRepository.findAllWithDetails();
    }

    public List<Payment> getPaymentsByMember(Long memberId) {
        return paymentRepository.findByMemberId(memberId);
    }

    @Transactional
    public Payment updatePayment(Long id, FinanceDTOs.UpdatePaymentRequest req) {
        Payment p = paymentRepository.findById(id)
            .orElseThrow(() -> new AppException("Payment not found", HttpStatus.NOT_FOUND));
        p.setPaymentDate(req.getPaymentDate());
        p.setAmount(req.getAmount());
        p.setPaymentMethod(req.getPaymentMethod());
        p.setNotes(req.getNotes());
        Payment saved = paymentRepository.save(p);
        activityLogService.log("Payment record updated", "Payment", id, "Amount: ₹" + req.getAmount());
        return saved;
    }

    public List<ExpenseCategory> getAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    @Transactional
    public ExpenseCategory createCategory(String name) {
        if (name == null || name.isBlank()) {
            throw new AppException("Category name is required.");
        }
        String trimmed = name.trim();
        if (categoryRepository.existsByNameIgnoreCase(trimmed)) {
            throw new AppException("Category '" + trimmed + "' already exists.");
        }
        ExpenseCategory saved = categoryRepository.save(
            ExpenseCategory.builder().name(trimmed).isDefault(false).build()
        );
        activityLogService.log("Expense category created: " + trimmed, "ExpenseCategory", saved.getId(), null);
        return saved;
    }

    @Transactional
    public void deleteCategory(Long id) {
        ExpenseCategory cat = categoryRepository.findById(id)
            .orElseThrow(() -> new AppException("Category not found."));
        if (cat.isDefault()) {
            throw new AppException("Cannot delete a default category.");
        }
        categoryRepository.deleteById(id);
        activityLogService.log("Expense category deleted: " + cat.getName(), "ExpenseCategory", id, null);
    }

    public Map<String, Object> generateReportData(String period, LocalDate date) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Payment> payments;
        List<Expense> expenses;
        BigDecimal totalRev, totalExp;

        switch (period == null ? "monthly" : period.toLowerCase()) {
            case "daily" -> {
                payments = paymentRepository.findByDateRange(date, date);
                expenses = expenseRepository.findByDate(date);
                totalRev = paymentRepository.sumByDate(date);
                totalExp = expenseRepository.sumByDate(date);
                data.put("period", "Daily Report - " + date);
            }
            case "monthly" -> {
                payments = paymentRepository.findByDateRange(
                    date.withDayOfMonth(1), date.withDayOfMonth(date.lengthOfMonth()));
                expenses = expenseRepository.findByYearAndMonth(date.getYear(), date.getMonthValue());
                totalRev = paymentRepository.sumByYearAndMonth(date.getYear(), date.getMonthValue());
                totalExp = expenseRepository.sumByYearAndMonth(date.getYear(), date.getMonthValue());
                data.put("period", "Monthly Report - " + Month.of(date.getMonthValue()) + " " + date.getYear());
            }
            default -> {
                payments = paymentRepository.findByDateRange(
                    LocalDate.of(date.getYear(), 1, 1), LocalDate.of(date.getYear(), 12, 31));
                expenses = expenseRepository.findByYear(date.getYear());
                totalRev = paymentRepository.sumByYear(date.getYear());
                totalExp = expenseRepository.sumByYear(date.getYear());
                data.put("period", "Yearly Report - " + date.getYear());
            }
        }

        data.put("payments", payments);
        data.put("expenses", expenses);
        data.put("totalRevenue", totalRev);
        data.put("totalExpenses", totalExp);
        data.put("totalProfit", totalRev.subtract(totalExp));
        data.put("generatedAt", java.time.LocalDateTime.now().toString());
        return data;
    }
}
