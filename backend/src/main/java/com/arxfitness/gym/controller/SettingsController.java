package com.arxfitness.gym.controller;

import com.arxfitness.gym.service.SettingsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/settings")
public class SettingsController {

    @Autowired private SettingsService settingsService;

    @GetMapping
    public ResponseEntity<?> getSettings() {
        return ResponseEntity.ok(Map.of("success", true, "data", settingsService.getAllSettings()));
    }

    @PutMapping
    public ResponseEntity<?> updateSettings(@RequestBody Map<String, String> settings) {
        settingsService.updateSettings(settings);
        return ResponseEntity.ok(Map.of("success", true, "message", "Settings saved."));
    }

    @PutMapping("/{key}")
    public ResponseEntity<?> updateSetting(@PathVariable String key, @RequestBody Map<String, String> body) {
        settingsService.updateSetting(key, body.get("value"));
        return ResponseEntity.ok(Map.of("success", true, "message", "Setting updated."));
    }
}
