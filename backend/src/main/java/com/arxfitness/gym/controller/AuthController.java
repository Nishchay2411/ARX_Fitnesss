package com.arxfitness.gym.controller;

import com.arxfitness.gym.dto.AuthDTOs;
import com.arxfitness.gym.model.Admin;
import com.arxfitness.gym.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired private AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody AuthDTOs.LoginRequest req, HttpServletRequest httpReq) {
        String ip = httpReq.getHeader("X-Forwarded-For");
        if (ip == null) ip = httpReq.getRemoteAddr();
        AuthDTOs.LoginResponse resp = authService.login(req.getEmail(), req.getPassword(), ip);
        return ResponseEntity.ok(Map.of("success", true, "data", resp));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody AuthDTOs.ForgotPasswordRequest req) {
        authService.requestPasswordReset(req.getEmail());
        return ResponseEntity.ok(Map.of(
            "success", true,
            "message", "If an active admin account exists for this email, a password reset token has been generated. Check server logs or configured email."
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody AuthDTOs.ResetPasswordRequest req) {
        authService.resetPassword(req.getToken(), req.getNewPassword());
        return ResponseEntity.ok(Map.of("success", true, "message", "Password has been reset successfully. You can now log in."));
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@Valid @RequestBody AuthDTOs.ChangePasswordRequest req,
                                            Authentication auth) {
        authService.changePassword(auth.getName(), req.getCurrentPassword(), req.getNewPassword());
        return ResponseEntity.ok(Map.of("success", true, "message", "Password changed successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth) {
        return ResponseEntity.ok(Map.of("success", true, "email", auth.getName()));
    }

    @GetMapping("/admins")
    public ResponseEntity<?> listAdmins() {
        List<Admin> admins = authService.getAllAdmins();
        List<Map<String, Object>> result = admins.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("username", a.getUsername());
            m.put("email", a.getEmail());
            m.put("displayName", a.getDisplayName());
            m.put("active", a.isActive());
            m.put("createdAt", a.getCreatedAt());
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(Map.of("success", true, "data", result));
    }

    @PostMapping("/admins")
    public ResponseEntity<?> createAdmin(@RequestBody Map<String, String> body, Authentication auth) {
        Admin created = authService.createAdmin(
            body.get("username"), body.get("email"), body.get("displayName"),
            body.get("password"), auth.getName()
        );
        return ResponseEntity.ok(Map.of("success", true, "message",
            "Admin access provisioned for " + created.getEmail() + " (using shared admin credentials)"));
    }

    @DeleteMapping("/admins/{id}")
    public ResponseEntity<?> deactivateAdmin(@PathVariable Long id) {
        authService.deactivateAdmin(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Admin deactivated."));
    }
}
