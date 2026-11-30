package com.arxfitness.gym.controller;

import com.arxfitness.gym.model.ActivityLog;
import com.arxfitness.gym.service.ActivityLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/activity-logs")
public class ActivityLogController {

    @Autowired private ActivityLogService activityLogService;

    @GetMapping
    public ResponseEntity<?> getLogs() {
        List<ActivityLog> logs = activityLogService.getAllLogs();
        List<Map<String, Object>> data = logs.stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("action", l.getAction());
            m.put("entityType", l.getEntityType());
            m.put("entityId", l.getEntityId());
            m.put("details", l.getDetails());
            m.put("adminIdentity", l.getAdminIdentity());
            m.put("performedAt", l.getPerformedAt());
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }
}
