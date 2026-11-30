package com.arxfitness.gym.service;

import com.arxfitness.gym.model.ApplicationSetting;
import com.arxfitness.gym.repository.ApplicationSettingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class SettingsService {

    private static final Set<String> PROTECTED_KEYS = Set.of(
        "whatsapp_access_token",
        "whatsapp_phone_number_id",
        "whatsapp_enabled"
    );

    @Autowired private ApplicationSettingRepository settingRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private ActivityLogService activityLogService;

    public Map<String, Object> getAllSettings() {
        Map<String, Object> map = new LinkedHashMap<>();
        settingRepository.findAll().forEach(s -> {
            if (!PROTECTED_KEYS.contains(s.getSettingKey())) {
                map.put(s.getSettingKey(), s.getSettingValue());
            }
        });
        // Safe WhatsApp status derived solely from backend environment variables
        map.put("whatsappConfigured", notificationService.isWhatsappConfigured());
        map.put("whatsappStatusMessage", notificationService.getWhatsappStatusMessage());
        return map;
    }

    public String getSetting(String key, String defaultValue) {
        return settingRepository.findBySettingKey(key)
            .map(ApplicationSetting::getSettingValue)
            .orElse(defaultValue);
    }

    @Transactional
    public void updateSetting(String key, String value) {
        if (PROTECTED_KEYS.contains(key)) {
            return; // Ignore secret/env-only keys from client payloads
        }
        ApplicationSetting setting = settingRepository.findBySettingKey(key)
            .orElseGet(() -> {
                ApplicationSetting s = new ApplicationSetting();
                s.setSettingKey(key);
                return s;
            });
        setting.setSettingValue(value);
        settingRepository.save(setting);
    }

    @Transactional
    public void updateSettings(Map<String, String> settings) {
        settings.forEach(this::updateSetting);
        activityLogService.log("Application settings updated", "Settings", null, null);
    }
}
