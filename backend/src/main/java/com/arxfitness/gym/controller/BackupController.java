package com.arxfitness.gym.controller;

import com.arxfitness.gym.model.DatabaseBackup;
import com.arxfitness.gym.service.BackupService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/backups")
public class BackupController {

    @Autowired private BackupService backupService;

    @GetMapping
    public ResponseEntity<?> listBackups() {
        List<DatabaseBackup> backups = backupService.getAllBackups();
        List<Map<String, Object>> data = backups.stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("filename", b.getFilename());
            m.put("fileSize", b.getFileSize());
            m.put("backupType", b.getBackupType().name());
            m.put("status", b.getStatus().toString());
            m.put("createdAt", b.getCreatedAt());
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }

    @PostMapping
    public ResponseEntity<?> createBackup() throws Exception {
        DatabaseBackup backup = backupService.createBackup(DatabaseBackup.BackupType.Manual);
        return ResponseEntity.ok(Map.of("success", true, "message",
            "Backup created: " + backup.getFilename(), "backupId", backup.getId()));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<FileSystemResource> downloadBackup(@PathVariable Long id) throws Exception {
        Path file = backupService.getBackupFile(id);
        FileSystemResource resource = new FileSystemResource(file);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getFileName() + "\"")
            .body(resource);
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<?> restoreBackup(@PathVariable Long id) throws Exception {
        backupService.restoreFromBackupId(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Database successfully restored from backup."));
    }

    @PostMapping(value = "/restore-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> restoreUpload(@RequestParam("file") MultipartFile file) throws Exception {
        backupService.restoreFromUpload(file);
        return ResponseEntity.ok(Map.of("success", true, "message", "Database successfully restored from uploaded backup file."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteBackup(@PathVariable Long id) throws Exception {
        backupService.deleteBackupRecord(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Backup deleted."));
    }
}
