package com.arxfitness.gym.service;

import com.arxfitness.gym.model.ActivityLog;
import com.arxfitness.gym.repository.ActivityLogRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class ActivityLogService {

    @Autowired private ActivityLogRepository activityLogRepository;

    public void log(String action, String entityType, Long entityId, String details) {
        String identity = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            identity = "Shared Admin Session (" + auth.getName() + ")";
        }
        ActivityLog logEntry = ActivityLog.builder()
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(details)
                .adminIdentity(identity)
                .build();
        activityLogRepository.save(logEntry);
    }

    public void log(String action) {
        log(action, null, null, null);
    }

    public List<ActivityLog> getAllLogs() {
        return activityLogRepository.findAllByOrderByPerformedAtDesc();
    }

    public List<ActivityLog> getRecentLogs() {
        return activityLogRepository.findTop50ByOrderByPerformedAtDesc();
    }
}
