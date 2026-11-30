package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.MembershipPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MembershipPlanRepository extends JpaRepository<MembershipPlan, Long> {
    List<MembershipPlan> findByActiveTrueOrderByDurationMonthsAsc();
    List<MembershipPlan> findAllByOrderByCreatedAtAsc();
}

