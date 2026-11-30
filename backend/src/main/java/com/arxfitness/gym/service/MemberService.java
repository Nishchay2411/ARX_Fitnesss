package com.arxfitness.gym.service;

import com.arxfitness.gym.dto.MemberDTOs;
import com.arxfitness.gym.exception.AppException;
import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class MemberService {

    @Autowired private MemberRepository memberRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ActivityLogService activityLogService;
    @Autowired private NotificationService notificationService;
    @Autowired private SettingsService settingsService;

    @Transactional
    public Member registerMember(MemberDTOs.CreateMemberRequest req) {
        MembershipPlan plan = planRepository.findById(req.getPlanId())
                .orElseThrow(() -> new AppException("Membership plan not found."));
        if (!plan.isActive()) {
            throw new AppException("Selected membership plan is inactive.");
        }

        validateFullPayment(plan, req.getPaymentAmount());

        LocalDate start = req.getMembershipStartDate();
        LocalDate expiry = calculateExpiry(plan, start, req.getCustomDurationDays());
        Membership.MembershipStatus status = resolveStatusForDates(expiry);

        Member member = Member.builder()
                .fullName(req.getFullName().trim())
                .mobileNumber(req.getMobileNumber().trim())
                .gender(req.getGender())
                .joiningDate(req.getJoiningDate())
                .build();
        member = memberRepository.save(member);

        BigDecimal snapshotPrice = plan.isCustom() ? req.getPaymentAmount() : plan.getPrice();
        Membership membership = Membership.builder()
                .member(member)
                .plan(plan)
                .planName(plan.getName())
                .planPrice(snapshotPrice)
                .startDate(start)
                .expiryDate(expiry)
                .status(status)
                .build();
        membership = membershipRepository.save(membership);

        Payment payment = Payment.builder()
                .member(member)
                .membership(membership)
                .amount(req.getPaymentAmount())
                .paymentDate(req.getPaymentDate())
                .paymentMethod(req.getPaymentMethod())
                .paymentType(Payment.PaymentType.New_Membership)
                .build();
        paymentRepository.save(payment);

        activityLogService.log("Member added: " + member.getFullName(), "Member", member.getId(),
            "Plan: " + plan.getName() + ", Expiry: " + expiry);

        Notification memberNotif = notificationService.createNotification(
            "NEW_MEMBER",
            "New Member Registered",
            member.getFullName() + " registered on " + plan.getName() + " plan.",
            member
        );
        notificationService.createNotification(
            "PAYMENT",
            "Payment Recorded",
            "Received ₹" + req.getPaymentAmount() + " (" + req.getPaymentMethod() + ") from " + member.getFullName(),
            member
        );
        notificationService.sendWhatsAppMembershipActivated(member, membership, memberNotif);

        return member;
    }

    @Transactional
    public Member updateMember(Long memberId, MemberDTOs.UpdateMemberRequest req) {
        Member member = getMemberOrThrow(memberId);
        member.setFullName(req.getFullName().trim());
        member.setMobileNumber(req.getMobileNumber().trim());
        member.setGender(req.getGender());
        Member saved = memberRepository.save(member);
        activityLogService.log("Member edited: " + member.getFullName(), "Member", memberId, null);
        return saved;
    }

    @Transactional
    public void deleteMember(Long memberId) {
        Member member = getMemberOrThrow(memberId);
        String name = member.getFullName();
        notificationRepository.clearMemberReference(memberId);
        memberRepository.delete(member);
        activityLogService.log("Member deleted: " + name, "Member", memberId, null);
    }

    public List<Member> searchMembers(String name) {
        if (name == null || name.isBlank()) {
            return memberRepository.findAll();
        }
        return memberRepository.findByFullNameContainingIgnoreCaseOrderByCreatedAtDesc(name.trim());
    }

    public Member getMemberOrThrow(Long id) {
        return memberRepository.findById(id)
            .orElseThrow(() -> new AppException("Member not found", HttpStatus.NOT_FOUND));
    }

    @Transactional
    public Membership renewMembership(Long memberId, MemberDTOs.RenewMembershipRequest req) {
        Member member = getMemberOrThrow(memberId);
        Membership current = membershipRepository.findTopByMemberOrderByIdDesc(member)
            .orElse(null);

        MembershipPlan plan = planRepository.findById(req.getPlanId())
                .orElseThrow(() -> new AppException("Plan not found."));
        if (!plan.isActive()) {
            throw new AppException("Selected membership plan is inactive.");
        }

        validateFullPayment(plan, req.getPaymentAmount());

        LocalDate newStart;
        if (current == null ||
            current.getStatus() == Membership.MembershipStatus.Expired ||
            current.getStatus() == Membership.MembershipStatus.Cancelled) {
            newStart = req.getPaymentDate();
        } else {
            // Extend directly from existing expiry date
            newStart = current.getExpiryDate().isBefore(LocalDate.now())
                ? req.getPaymentDate()
                : current.getExpiryDate();
        }
        LocalDate newExpiry = calculateExpiry(plan, newStart, req.getCustomDurationDays());
        Membership.MembershipStatus status = resolveStatusForDates(newExpiry);

        BigDecimal snapshotPrice = plan.isCustom() ? req.getPaymentAmount() : plan.getPrice();
        Membership newMembership = Membership.builder()
                .member(member)
                .plan(plan)
                .planName(plan.getName())
                .planPrice(snapshotPrice)
                .startDate(newStart)
                .expiryDate(newExpiry)
                .status(status)
                .build();
        newMembership = membershipRepository.save(newMembership);

        Payment payment = Payment.builder()
                .member(member)
                .membership(newMembership)
                .amount(req.getPaymentAmount())
                .paymentDate(req.getPaymentDate())
                .paymentMethod(req.getPaymentMethod())
                .paymentType(Payment.PaymentType.Renewal)
                .build();
        paymentRepository.save(payment);

        activityLogService.log("Membership renewed for: " + member.getFullName(), "Member", memberId,
            "Plan: " + plan.getName() + ", New expiry: " + newExpiry);

        Notification renewNotif = notificationService.createNotification(
            "RENEWAL",
            "Membership Renewed",
            member.getFullName() + "'s membership renewed until " + newExpiry,
            member
        );
        notificationService.createNotification(
            "PAYMENT",
            "Payment Recorded",
            "Received ₹" + req.getPaymentAmount() + " (" + req.getPaymentMethod() + ") renewal from " + member.getFullName(),
            member
        );
        notificationService.sendWhatsAppMembershipRenewed(member, newMembership, renewNotif);

        return newMembership;
    }

    @Transactional
    public Membership freezeMembership(Long memberId, int freezeDays) {
        if (freezeDays < 1) {
            throw new AppException("Freeze days must be at least 1.");
        }
        Member member = getMemberOrThrow(memberId);
        Membership ms = membershipRepository.findTopByMemberOrderByIdDesc(member)
            .orElseThrow(() -> new AppException("No membership found."));

        if (ms.getStatus() != Membership.MembershipStatus.Active &&
            ms.getStatus() != Membership.MembershipStatus.Expiring_Soon) {
            throw new AppException("Only active or expiring-soon memberships can be frozen.");
        }

        LocalDate freezeStart = LocalDate.now();
        LocalDate freezeEnd = freezeStart.plusDays(freezeDays);
        LocalDate newExpiry = ms.getExpiryDate().plusDays(freezeDays);

        ms.setStatus(Membership.MembershipStatus.Frozen);
        ms.setFreezeStart(freezeStart);
        ms.setFreezeEnd(freezeEnd);
        ms.setFreezeDays(ms.getFreezeDays() + freezeDays);
        ms.setExpiryDate(newExpiry);
        Membership saved = membershipRepository.save(ms);

        activityLogService.log("Membership frozen for: " + member.getFullName(), "Member", memberId,
            "Freeze days: " + freezeDays + ", New expiry: " + newExpiry);
        return saved;
    }

    @Transactional
    public Membership unfreezeMembership(Long memberId) {
        Member member = getMemberOrThrow(memberId);
        Membership ms = membershipRepository.findTopByMemberOrderByIdDesc(member)
            .orElseThrow(() -> new AppException("No membership found."));

        if (ms.getStatus() != Membership.MembershipStatus.Frozen) {
            throw new AppException("Only frozen memberships can be unfrozen.");
        }

        LocalDate today = LocalDate.now();
        if (ms.getFreezeStart() != null && ms.getFreezeEnd() != null) {
            int plannedDays = (int) Math.max(0, ChronoUnit.DAYS.between(ms.getFreezeStart(), ms.getFreezeEnd()));
            int actualDays = (int) Math.min(plannedDays, Math.max(0, ChronoUnit.DAYS.between(ms.getFreezeStart(), today)));
            int unusedDays = Math.max(0, plannedDays - actualDays);

            ms.setExpiryDate(ms.getExpiryDate().minusDays(unusedDays));
            ms.setFreezeDays(Math.max(0, ms.getFreezeDays() - unusedDays));
        }

        ms.setFreezeStart(null);
        ms.setFreezeEnd(null);
        ms.setStatus(resolveStatusForDates(ms.getExpiryDate()));
        Membership saved = membershipRepository.save(ms);

        activityLogService.log("Membership unfrozen for: " + member.getFullName(), "Member", memberId,
            "Restored status: " + saved.getStatus() + ", Expiry: " + saved.getExpiryDate());
        return saved;
    }

    @Transactional
    public Membership cancelMembership(Long memberId, String note) {
        Member member = getMemberOrThrow(memberId);
        Membership ms = membershipRepository.findTopByMemberOrderByIdDesc(member)
            .orElseThrow(() -> new AppException("No membership found."));

        if (ms.getStatus() == Membership.MembershipStatus.Cancelled) {
            throw new AppException("Membership is already cancelled.");
        }

        ms.setStatus(Membership.MembershipStatus.Cancelled);
        ms.setCancelledAt(LocalDateTime.now());
        ms.setCancellationNote(note);
        Membership saved = membershipRepository.save(ms);

        activityLogService.log("Membership cancelled for: " + member.getFullName(), "Member", memberId, note);
        return saved;
    }

    public List<Membership> getMemberMemberships(Long memberId) {
        Member member = getMemberOrThrow(memberId);
        return membershipRepository.findByMemberOrderByCreatedAtDesc(member);
    }

    private void validateFullPayment(MembershipPlan plan, BigDecimal paymentAmount) {
        if (paymentAmount == null || paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException("Full payment amount greater than ₹0 is required.");
        }
        if (!plan.isCustom() && plan.getPrice() != null && plan.getPrice().compareTo(BigDecimal.ZERO) > 0) {
            if (paymentAmount.compareTo(plan.getPrice()) != 0) {
                throw new AppException("Partial or mismatched payments are not allowed. Full plan amount (₹" + plan.getPrice() + ") is required.");
            }
        }
    }

    private LocalDate calculateExpiry(MembershipPlan plan, LocalDate start, Integer customDays) {
        if (plan.isCustom()) {
            if (customDays == null || customDays < 1) {
                throw new AppException("Custom duration in days is required for custom plans.");
            }
            return start.plusDays(customDays);
        } else if (plan.getDurationDays() != null && plan.getDurationDays() > 0) {
            return start.plusDays(plan.getDurationDays());
        } else if (plan.getDurationMonths() != null && plan.getDurationMonths() > 0) {
            return start.plusMonths(plan.getDurationMonths());
        }
        throw new AppException("Plan has no valid duration defined.");
    }

    public int getReminderDays() {
        try {
            return Math.max(1, Integer.parseInt(settingsService.getSetting("expiry_reminder_days", "7")));
        } catch (Exception e) {
            return 7;
        }
    }

    private Membership.MembershipStatus resolveStatusForDates(LocalDate expiryDate) {
        LocalDate today = LocalDate.now();
        int reminderDays = getReminderDays();
        if (expiryDate.isBefore(today)) {
            return Membership.MembershipStatus.Expired;
        } else if (!expiryDate.isAfter(today.plusDays(reminderDays))) {
            return Membership.MembershipStatus.Expiring_Soon;
        }
        return Membership.MembershipStatus.Active;
    }

    @Transactional
    public void updateMembershipStatuses() {
        LocalDate today = LocalDate.now();
        int reminderDays = getReminderDays();
        LocalDate soonThreshold = today.plusDays(reminderDays);

        // Active -> Expiring Soon
        membershipRepository.findLatestByStatus(Membership.MembershipStatus.Active)
            .stream()
            .filter(m -> !m.getExpiryDate().isBefore(today) && !m.getExpiryDate().isAfter(soonThreshold))
            .forEach(m -> {
                m.setStatus(Membership.MembershipStatus.Expiring_Soon);
                membershipRepository.save(m);
            });

        // Active / Expiring Soon -> Expired
        membershipRepository.findLatestByStatuses(List.of(
                Membership.MembershipStatus.Active,
                Membership.MembershipStatus.Expiring_Soon
            ))
            .stream()
            .filter(m -> m.getExpiryDate().isBefore(today))
            .forEach(m -> {
                m.setStatus(Membership.MembershipStatus.Expired);
                membershipRepository.save(m);
                Notification expNotif = notificationService.createNotification("EXPIRED", "Membership Expired",
                    m.getMember().getFullName() + "'s membership expired on " + m.getExpiryDate(), m.getMember());
                notificationService.sendWhatsAppMembershipExpired(m.getMember(), m, expNotif);
            });

        // Frozen -> restore status when freeze period ends
        membershipRepository.findLatestByStatus(Membership.MembershipStatus.Frozen)
            .stream()
            .filter(m -> m.getFreezeEnd() != null && !today.isBefore(m.getFreezeEnd()))
            .forEach(m -> {
                m.setFreezeStart(null);
                m.setFreezeEnd(null);
                m.setStatus(resolveStatusForDates(m.getExpiryDate()));
                membershipRepository.save(m);
                activityLogService.log("Membership unfrozen automatically: " + m.getMember().getFullName(),
                    "Member", m.getMember().getId(), "Restored status: " + m.getStatus());
            });
    }
}
