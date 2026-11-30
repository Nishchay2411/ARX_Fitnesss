package com.arxfitness.gym.service;

import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired private NotificationRepository notificationRepository;

    @Value("${app.whatsapp.enabled:false}")
    private boolean whatsappEnabled;

    @Value("${app.whatsapp.phone-number-id:}")
    private String phoneNumberId;

    @Value("${app.whatsapp.access-token:}")
    private String accessToken;

    @Value("${app.whatsapp.api-url:https://graph.facebook.com/v19.0}")
    private String apiUrl;

    public boolean isWhatsappConfigured() {
        return whatsappEnabled && phoneNumberId != null && !phoneNumberId.isBlank()
               && accessToken != null && !accessToken.isBlank();
    }

    public String getWhatsappStatusMessage() {
        if (!whatsappEnabled) {
            return "Disabled (set WHATSAPP_ENABLED=true and credentials in environment variables to enable).";
        }
        if (phoneNumberId == null || phoneNumberId.isBlank() || accessToken == null || accessToken.isBlank()) {
            return "Incomplete configuration (WHATSAPP_PHONE_NUMBER_ID or WHATSAPP_ACCESS_TOKEN missing in environment).";
        }
        return "Configured and active via environment variables.";
    }

    @Transactional
    public Notification createNotification(String type, String title, String message, Member member) {
        Notification notif = Notification.builder()
                .type(type)
                .title(title)
                .message(message)
                .member(member)
                .read(false)
                .whatsappSent(false)
                .build();
        return notificationRepository.save(notif);
    }

    @Transactional
    public void markAllRead() {
        List<Notification> unread = notificationRepository.findByReadFalseOrderByCreatedAtDesc();
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }

    @Transactional
    public void markRead(Long id) {
        notificationRepository.findById(id).ifPresent(n -> {
            n.setRead(true);
            notificationRepository.save(n);
        });
    }

    public long getUnreadCount() {
        return notificationRepository.countByReadFalse();
    }

    public List<Notification> getAllNotifications() {
        return notificationRepository.findAllOrderByCreatedAtDesc();
    }

    public void sendWhatsAppMembershipActivated(Member member, Membership ms, Notification notif) {
        sendWhatsAppOrMarkStatus(member.getMobileNumber(), "arx_membership_activated",
            List.of(member.getFullName(), ms.getPlanName(), ms.getExpiryDate().format(DATE_FMT)), notif);
    }

    public void sendWhatsAppMembershipRenewed(Member member, Membership ms, Notification notif) {
        sendWhatsAppOrMarkStatus(member.getMobileNumber(), "arx_membership_renewed",
            List.of(member.getFullName(), ms.getPlanName(), ms.getExpiryDate().format(DATE_FMT)), notif);
    }

    public void sendWhatsAppMembershipExpired(Member member, Membership ms, Notification notif) {
        sendWhatsAppOrMarkStatus(member.getMobileNumber(), "arx_membership_expired",
            List.of(member.getFullName(), ms.getExpiryDate().format(DATE_FMT)), notif);
    }

    public void sendWhatsAppExpiryReminder(Member member, Membership ms, Notification notif) {
        sendWhatsAppOrMarkStatus(member.getMobileNumber(), "arx_expiry_reminder",
            List.of(member.getFullName(), ms.getExpiryDate().format(DATE_FMT)), notif);
    }

    private void sendWhatsAppOrMarkStatus(String mobileNumber, String templateName, List<String> params, Notification notif) {
        if (!isWhatsappConfigured()) {
            if (notif != null) {
                notif.setWhatsappSent(false);
                notif.setWhatsappStatus("Not Configured");
                notificationRepository.save(notif);
            }
            return;
        }

        try {
            RestTemplate restTemplate = new RestTemplate();
            String url = apiUrl + "/" + phoneNumberId + "/messages";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(accessToken);

            List<Map<String, Object>> components = new ArrayList<>();
            if (!params.isEmpty()) {
                Map<String, Object> body = new HashMap<>();
                body.put("type", "body");
                List<Map<String, String>> bodyParams = new ArrayList<>();
                for (String p : params) {
                    bodyParams.add(Map.of("type", "text", "text", p));
                }
                body.put("parameters", bodyParams);
                components.add(body);
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messaging_product", "whatsapp");
            payload.put("to", "91" + mobileNumber);
            payload.put("type", "template");
            payload.put("template", Map.of(
                "name", templateName,
                "language", Map.of("code", "en"),
                "components", components
            ));

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);
            ResponseEntity<String> response = restTemplate.postForEntity(url, request, String.class);

            boolean ok = response.getStatusCode().is2xxSuccessful();
            if (notif != null) {
                notif.setWhatsappSent(ok);
                notif.setWhatsappStatus(ok ? "Sent" : "Failed");
                notificationRepository.save(notif);
            }
            log.info("WhatsApp {} to {}: {}", templateName, mobileNumber, ok ? "Sent" : "Failed");
        } catch (Exception e) {
            if (notif != null) {
                notif.setWhatsappSent(false);
                notif.setWhatsappStatus("Failed");
                notificationRepository.save(notif);
            }
            log.error("Failed to send WhatsApp notification: {}", e.getMessage());
        }
    }
}
