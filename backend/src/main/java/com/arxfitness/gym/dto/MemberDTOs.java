package com.arxfitness.gym.dto;

import com.arxfitness.gym.model.Member;
import lombok.Data;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public class MemberDTOs {

    @Data
    public static class CreateMemberRequest {
        @NotBlank(message = "Full name is required")
        @Size(max = 200)
        private String fullName;

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[6-9]\\d{9}$", message = "Enter a valid 10-digit Indian mobile number")
        private String mobileNumber;

        @NotNull(message = "Gender is required")
        private Member.Gender gender;

        @NotNull(message = "Joining date is required")
        private LocalDate joiningDate;

        // Membership step
        @NotNull(message = "Membership plan is required")
        private Long planId;

        @NotNull(message = "Membership start date is required")
        private LocalDate membershipStartDate;

        // For custom plans
        private Integer customDurationDays;

        // Payment step
        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "1.0", message = "Amount must be greater than 0")
        private java.math.BigDecimal paymentAmount;

        @NotNull(message = "Payment date is required")
        private LocalDate paymentDate;

        @NotNull(message = "Payment method is required")
        private com.arxfitness.gym.model.Payment.PaymentMethod paymentMethod;
    }

    @Data
    public static class UpdateMemberRequest {
        @NotBlank(message = "Full name is required")
        @Size(max = 200)
        private String fullName;

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[6-9]\\d{9}$", message = "Enter a valid 10-digit Indian mobile number")
        private String mobileNumber;

        @NotNull(message = "Gender is required")
        private Member.Gender gender;
    }

    @Data
    public static class MemberResponse {
        private Long id;
        private String fullName;
        private String mobileNumber;
        private String gender;
        private LocalDate joiningDate;
        private String currentStatus;
        private LocalDate membershipExpiry;
        private Long activeMembershipId;
    }

    @Data
    public static class RenewMembershipRequest {
        @NotNull(message = "Plan is required")
        private Long planId;

        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "1.0")
        private java.math.BigDecimal paymentAmount;

        @NotNull(message = "Payment date is required")
        private LocalDate paymentDate;

        @NotNull(message = "Payment method is required")
        private com.arxfitness.gym.model.Payment.PaymentMethod paymentMethod;

        private Integer customDurationDays;
    }

    @Data
    public static class FreezeMembershipRequest {
        @NotNull(message = "Freeze days required")
        @Min(value = 1, message = "Must freeze for at least 1 day")
        private Integer freezeDays;
    }

    @Data
    public static class CancelMembershipRequest {
        private String cancellationNote;
    }
}

