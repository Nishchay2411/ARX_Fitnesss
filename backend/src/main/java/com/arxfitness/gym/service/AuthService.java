package com.arxfitness.gym.service;

import com.arxfitness.gym.dto.AuthDTOs;
import com.arxfitness.gym.exception.AppException;
import com.arxfitness.gym.model.Admin;
import com.arxfitness.gym.model.LoginAttempt;
import com.arxfitness.gym.model.PasswordResetToken;
import com.arxfitness.gym.repository.AdminRepository;
import com.arxfitness.gym.repository.LoginAttemptRepository;
import com.arxfitness.gym.repository.PasswordResetTokenRepository;
import com.arxfitness.gym.util.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;
    private static final int RESET_TOKEN_MINUTES = 30;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired private AdminRepository adminRepository;
    @Autowired private LoginAttemptRepository loginAttemptRepository;
    @Autowired private PasswordResetTokenRepository resetTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ActivityLogService activityLogService;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;

    @Transactional(noRollbackFor = AppException.class)
    public AuthDTOs.LoginResponse login(String rawEmail, String password, String ipAddress) {
        String email = rawEmail.trim().toLowerCase();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusMinutes(LOCKOUT_MINUTES);

        // Count consecutive failed attempts since last success within lockout window
        List<LoginAttempt> recent = loginAttemptRepository.findRecentAttempts(email, since);
        int consecutiveFails = 0;
        LocalDateTime latestFailTime = null;
        for (LoginAttempt attempt : recent) {
            if (attempt.isSuccess()) break;
            consecutiveFails++;
            if (latestFailTime == null) latestFailTime = attempt.getAttemptedAt();
        }

        if (consecutiveFails >= MAX_ATTEMPTS && latestFailTime != null) {
            long minsLeft = Math.max(1, Duration.between(now, latestFailTime.plusMinutes(LOCKOUT_MINUTES)).toMinutes() + 1);
            throw new AppException(
                "Account locked due to 5 consecutive incorrect attempts. Try again in " + minsLeft + " minute(s).",
                HttpStatus.TOO_MANY_REQUESTS
            );
        }

        Optional<Admin> adminOpt = adminRepository.findByEmail(email);
        boolean success = adminOpt.isPresent() &&
            adminOpt.get().isActive() &&
            passwordEncoder.matches(password, adminOpt.get().getPasswordHash());

        loginAttemptRepository.save(LoginAttempt.builder()
                .email(email)
                .attemptedAt(now)
                .success(success)
                .ipAddress(ipAddress)
                .build());

        if (!success) {
            long remaining = MAX_ATTEMPTS - consecutiveFails - 1;
            String msg = remaining > 0
                ? "Invalid email or password. " + remaining + " attempt(s) remaining before 15-minute lockout."
                : "Invalid email or password. Account is now locked for " + LOCKOUT_MINUTES + " minutes.";
            throw new AppException(msg, HttpStatus.UNAUTHORIZED);
        }

        Admin admin = adminOpt.get();
        String token = jwtUtil.generateToken(admin.getEmail());
        activityLogService.log("Admin login", "Admin", admin.getId(), "IP: " + ipAddress);

        return new AuthDTOs.LoginResponse(token, admin.getDisplayName(), admin.getEmail(), jwtExpirationMs);
    }

    @Transactional
    public void changePassword(String email, String currentPassword, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new AppException("New password must be at least 8 characters long.");
        }
        Admin admin = adminRepository.findByEmail(email)
            .orElseThrow(() -> new AppException("Admin not found", HttpStatus.NOT_FOUND));

        if (!passwordEncoder.matches(currentPassword, admin.getPasswordHash())) {
            throw new AppException("Current password is incorrect.");
        }

        // Keep shared login credentials synchronized across all active admins
        String newHash = passwordEncoder.encode(newPassword);
        List<Admin> activeAdmins = adminRepository.findAll().stream().filter(Admin::isActive).toList();
        for (Admin a : activeAdmins) {
            a.setPasswordHash(newHash);
        }
        adminRepository.saveAll(activeAdmins);
        activityLogService.log("Shared admin password changed", "Admin", admin.getId(), null);
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = rawEmail.trim().toLowerCase();
        Optional<Admin> adminOpt = adminRepository.findByEmail(email);
        if (adminOpt.isEmpty() || !adminOpt.get().isActive()) {
            // Silently ignore unknown emails to avoid user enumeration
            return;
        }
        Admin admin = adminOpt.get();

        // Invalidate previous unused tokens
        List<PasswordResetToken> oldTokens = resetTokenRepository.findByAdminAndUsedFalse(admin);
        oldTokens.forEach(t -> t.setUsed(true));
        resetTokenRepository.saveAll(oldTokens);

        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        String token = "ARX-" + HexFormat.of().formatHex(bytes).toUpperCase();

        resetTokenRepository.save(PasswordResetToken.builder()
            .admin(admin)
            .token(token)
            .expiresAt(LocalDateTime.now().plusMinutes(RESET_TOKEN_MINUTES))
            .used(false)
            .build());

        log.info("Password reset token generated for {} (expires in {} min): {}", email, RESET_TOKEN_MINUTES, token);
        activityLogService.log("Password reset requested", "Admin", admin.getId(), "Email: " + email);
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new AppException("New password must be at least 8 characters long.");
        }
        PasswordResetToken resetToken = resetTokenRepository.findByToken(token.trim())
            .orElseThrow(() -> new AppException("Invalid password reset token."));

        if (resetToken.isUsed()) {
            throw new AppException("This reset token has already been used.");
        }
        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new AppException("This reset token has expired. Please request a new one.");
        }

        String newHash = passwordEncoder.encode(newPassword);
        List<Admin> activeAdmins = adminRepository.findAll().stream().filter(Admin::isActive).toList();
        for (Admin a : activeAdmins) {
            a.setPasswordHash(newHash);
        }
        adminRepository.saveAll(activeAdmins);

        resetToken.setUsed(true);
        resetTokenRepository.save(resetToken);

        // Reset consecutive lockout streak for that admin email
        loginAttemptRepository.save(LoginAttempt.builder()
            .email(resetToken.getAdmin().getEmail())
            .attemptedAt(LocalDateTime.now())
            .success(true)
            .ipAddress("password-reset")
            .build());

        activityLogService.log("Shared admin password reset via token", "Admin", resetToken.getAdmin().getId(), null);
    }

    public List<Admin> getAllAdmins() {
        return adminRepository.findAll();
    }

    @Transactional
    public Admin createAdmin(String username, String rawEmail, String displayName, String password, String currentAdminEmail) {
        if (username == null || username.isBlank() || rawEmail == null || rawEmail.isBlank() || displayName == null || displayName.isBlank()) {
            throw new AppException("Display name, username, and email are required.");
        }
        String email = rawEmail.trim().toLowerCase();
        String cleanUsername = username.trim();

        if (adminRepository.existsByEmail(email)) {
            throw new AppException("An admin with this email already exists.");
        }
        if (adminRepository.existsByUsername(cleanUsername)) {
            throw new AppException("An admin with this username already exists.");
        }

        Admin currentAdmin = adminRepository.findByEmail(currentAdminEmail)
            .orElseThrow(() -> new AppException("Current admin not found", HttpStatus.UNAUTHORIZED));

        String sharedHash = currentAdmin.getPasswordHash();
        if (password != null && !password.isBlank()) {
            if (!passwordEncoder.matches(password, sharedHash)) {
                throw new AppException("All admins share the same login password. Leave password blank to inherit the shared password, or enter the current shared password.");
            }
        }

        Admin admin = Admin.builder()
                .username(cleanUsername)
                .email(email)
                .displayName(displayName.trim())
                .passwordHash(sharedHash)
                .active(true)
                .createdBy(currentAdmin.getId())
                .build();
        Admin saved = adminRepository.save(admin);
        activityLogService.log("Admin access provisioned: " + email, "Admin", saved.getId(), "Display name: " + saved.getDisplayName());
        return saved;
    }

    @Transactional
    public void deactivateAdmin(Long adminId) {
        Admin admin = adminRepository.findById(adminId)
            .orElseThrow(() -> new AppException("Admin not found", HttpStatus.NOT_FOUND));
        long activeCount = adminRepository.findAll().stream().filter(Admin::isActive).count();
        if (activeCount <= 1 && admin.isActive()) {
            throw new AppException("Cannot deactivate the last active admin account.");
        }
        admin.setActive(false);
        adminRepository.save(admin);
        activityLogService.log("Admin access deactivated: " + admin.getEmail(), "Admin", adminId, null);
    }
}
