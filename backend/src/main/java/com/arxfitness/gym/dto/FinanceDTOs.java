package com.arxfitness.gym.dto;

import lombok.Data;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public class FinanceDTOs {

    @Data
    public static class CreateExpenseRequest {
        @NotBlank(message = "Title is required")
        @Size(max = 255)
        private String title;

        @NotNull(message = "Category is required")
        private Long categoryId;

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be positive")
        private BigDecimal amount;

        @NotNull(message = "Date is required")
        private LocalDate expenseDate;

        private String description;
    }

    @Data
    public static class UpdateExpenseRequest {
        @NotBlank private String title;
        @NotNull private Long categoryId;
        @NotNull @DecimalMin("0.01") private BigDecimal amount;
        @NotNull private LocalDate expenseDate;
        private String description;
    }

    @Data
    public static class DashboardStats {
        private BigDecimal todayRevenue;
        private BigDecimal monthRevenue;
        private BigDecimal yearRevenue;
        private BigDecimal todayExpenses;
        private BigDecimal monthExpenses;
        private BigDecimal yearExpenses;
        private BigDecimal totalExpenses;
        private BigDecimal todayProfit;
        private BigDecimal monthProfit;
        private BigDecimal yearProfit;
        private long totalActiveMembers;
        private long activeOnlyMembers;
        private long expiringSoonMembers;
        private long expiredMembers;
        private long frozenMembers;
        private long cancelledMembers;
        private long unreadNotifications;
    }

    @Data
    public static class MonthlyChartData {
        private int month;
        private String monthName;
        private BigDecimal revenue;
        private BigDecimal expenses;
        private BigDecimal profit;
    }

    @Data
    public static class UpdatePaymentRequest {
        @NotNull private LocalDate paymentDate;
        @NotNull @DecimalMin("0.01") private BigDecimal amount;
        @NotNull private com.arxfitness.gym.model.Payment.PaymentMethod paymentMethod;
        private String notes;
    }
}
