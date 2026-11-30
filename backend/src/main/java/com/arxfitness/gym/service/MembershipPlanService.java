package com.arxfitness.gym.service;

import com.arxfitness.gym.model.Membership;
import com.arxfitness.gym.model.MembershipPlan;
import com.arxfitness.gym.exception.AppException;
import com.arxfitness.gym.repository.MembershipPlanRepository;
import com.arxfitness.gym.repository.MembershipRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

@Service
public class MembershipPlanService {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private ActivityLogService activityLogService;

    public List<MembershipPlan> getAllPlans() {
        return planRepository.findAllByOrderByCreatedAtAsc();
    }

    public List<MembershipPlan> getActivePlans() {
        return planRepository.findByActiveTrueOrderByDurationMonthsAsc();
    }

    @Transactional
    public MembershipPlan createPlan(String name, Integer durationMonths, Integer durationDays,
                                     BigDecimal price, String description, boolean isCustom) {
        if (name == null || name.isBlank()) {
            throw new AppException("Plan name is required.");
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("Plan price must be 0 or greater.");
        }
        if (!isCustom && (durationMonths == null || durationMonths <= 0) && (durationDays == null || durationDays <= 0)) {
            throw new AppException("Fixed plans require a valid duration in months or days.");
        }

        MembershipPlan plan = MembershipPlan.builder()
                .name(name.trim())
                .durationMonths(durationMonths)
                .durationDays(durationDays)
                .price(price)
                .description(description)
                .active(true)
                .custom(isCustom)
                .build();
        MembershipPlan saved = planRepository.save(plan);
        activityLogService.log("Membership plan created: " + saved.getName(), "MembershipPlan", saved.getId(), "Price: ₹" + price);
        return saved;
    }

    @Transactional
    public MembershipPlan updatePlan(Long id, String name, Integer durationMonths, Integer durationDays,
                                     BigDecimal price, String description) {
        MembershipPlan plan = planRepository.findById(id)
            .orElseThrow(() -> new AppException("Plan not found", HttpStatus.NOT_FOUND));
        if (name == null || name.isBlank()) {
            throw new AppException("Plan name is required.");
        }
        plan.setName(name.trim());
        plan.setDurationMonths(durationMonths);
        plan.setDurationDays(durationDays);
        plan.setPrice(price);
        plan.setDescription(description);
        MembershipPlan saved = planRepository.save(plan);
        activityLogService.log("Membership plan updated: " + saved.getName(), "MembershipPlan", id, "Price: ₹" + price);
        return saved;
    }

    @Transactional
    public String deletePlan(Long id) {
        MembershipPlan plan = planRepository.findById(id)
            .orElseThrow(() -> new AppException("Plan not found", HttpStatus.NOT_FOUND));

        long activeUsage = membershipRepository.countByPlanIdAndStatusIn(
            id,
            List.of(
                Membership.MembershipStatus.Active,
                Membership.MembershipStatus.Expiring_Soon,
                Membership.MembershipStatus.Frozen
            )
        );
        if (activeUsage > 0) {
            throw new AppException("Cannot delete plan while " + activeUsage + " active/frozen membership(s) use it. Deactivate it instead.");
        }

        // Preserve historical membership snapshots while safely unlinking the plan reference
        List<Membership> historical = membershipRepository.findByPlanId(id);
        for (Membership ms : historical) {
            ms.setPlan(null);
        }
        membershipRepository.saveAll(historical);

        String planName = plan.getName();
        planRepository.delete(plan);
        activityLogService.log("Membership plan deleted: " + planName, "MembershipPlan", id, "Historical records preserved");
        return "Plan deleted successfully. Historical membership records preserved.";
    }

    @Transactional
    public MembershipPlan togglePlanActive(Long id) {
        MembershipPlan plan = planRepository.findById(id)
            .orElseThrow(() -> new AppException("Plan not found", HttpStatus.NOT_FOUND));
        plan.setActive(!plan.isActive());
        MembershipPlan saved = planRepository.save(plan);
        activityLogService.log("Membership plan " + (saved.isActive() ? "activated" : "deactivated") + ": " + saved.getName(),
            "MembershipPlan", id, null);
        return saved;
    }
}
