package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.ActivityLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findAllByOrderByPerformedAtDesc();
    List<ActivityLog> findTop50ByOrderByPerformedAtDesc();
}

