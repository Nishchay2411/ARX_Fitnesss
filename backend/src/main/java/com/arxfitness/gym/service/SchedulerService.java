package com.arxfitness.gym.service;

import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SchedulerService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerService.class);

    @Autowired private MemberService memberService;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private BackupService backupService;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        try {
            memberService.updateMembershipStatuses();
        } catch (Exception e) {
            log.warn("Startup status check skipped: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "0 5 0 * * *")
    public void dailyMembershipStatusUpdate() {
        memberService.updateMembershipStatuses();
        checkExpiryReminders();
    }

    @Scheduled(cron = "0 0 2 * * SUN")
    public void weeklyAutoBackup() {
        try {
            backupService.createBackup(DatabaseBackup.BackupType.Automatic);
        } catch (Exception e) {
            log.error("Weekly automatic backup failed: {}", e.getMessage());
        }
    }

    private void checkExpiryReminders() {
        LocalDate today = LocalDate.now();
        int days = memberService.getReminderDays();
        LocalDate reminder = today.plusDays(days);
        List<Membership> expiring = membershipRepository.findLatestExpiringSoon(
            List.of(Membership.MembershipStatus.Active, Membership.MembershipStatus.Expiring_Soon),
            today,
            reminder
        );
        LocalDateTime recentCutoff = LocalDateTime.now().minusDays(days);
        for (Membership ms : expiring) {
            boolean alreadyNotified = notificationRepository.existsByTypeAndMemberIdAndCreatedAtAfter(
                "EXPIRY_REMINDER", ms.getMember().getId(), recentCutoff
            );
            if (!alreadyNotified) {
                Notification notif = notificationService.createNotification(
                    "EXPIRY_REMINDER",
                    "Membership Expiring Soon",
                    ms.getMember().getFullName() + "'s membership expires on " + ms.getExpiryDate(),
                    ms.getMember()
                );
                notificationService.sendWhatsAppExpiryReminder(ms.getMember(), ms, notif);
            }
        }
    }
}
