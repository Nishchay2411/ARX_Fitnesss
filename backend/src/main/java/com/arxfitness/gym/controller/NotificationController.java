package com.arxfitness.gym.controller;

import com.arxfitness.gym.model.Notification;
import com.arxfitness.gym.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    @Autowired private NotificationService notificationService;

    @GetMapping
    public ResponseEntity<?> list() {
        List<Notification> notifs = notificationService.getAllNotifications();
        return ResponseEntity.ok(Map.of("success", true, "data",
            notifs.stream().map(this::notifToMap).collect(Collectors.toList())));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<?> unreadCount() {
        return ResponseEntity.ok(Map.of("success", true, "count", notificationService.getUnreadCount()));
    }

    @PostMapping("/mark-read/{id}")
    public ResponseEntity<?> markRead(@PathVariable Long id) {
        notificationService.markRead(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Marked as read."));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<?> markAllRead() {
        notificationService.markAllRead();
        return ResponseEntity.ok(Map.of("success", true, "message", "All notifications marked as read."));
    }

    private Map<String, Object> notifToMap(Notification n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("type", n.getType());
        m.put("title", n.getTitle());
        m.put("message", n.getMessage());
        m.put("memberId", n.getMember() != null ? n.getMember().getId() : null);
        m.put("memberName", n.getMember() != null ? n.getMember().getFullName() : null);
        m.put("read", n.isRead());
        m.put("whatsappSent", n.isWhatsappSent());
        m.put("whatsappStatus", n.getWhatsappStatus());
        m.put("createdAt", n.getCreatedAt());
        return m;
    }
}

