package com.arxfitness.gym.config;

import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class DataInitializer implements CommandLineRunner {

    @Autowired private AdminRepository adminRepository;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private ExpenseCategoryRepository categoryRepository;
    @Autowired private ApplicationSettingRepository settingRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @org.springframework.beans.factory.annotation.Value("${app.bootstrap.admin-email:admin@arxfitness.com}")
    private String adminEmail;

    @org.springframework.beans.factory.annotation.Value("${app.bootstrap.admin-password:Admin@1234}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if (adminRepository.count() == 0) {
            adminRepository.save(Admin.builder()
                .username("admin")
                .email(adminEmail.trim().toLowerCase())
                .passwordHash(passwordEncoder.encode(adminPassword))
                .displayName("ARX Admin")
                .active(true)
                .build());
        }

        if (planRepository.count() == 0) {
            planRepository.saveAll(List.of(
                MembershipPlan.builder().name("Monthly").durationMonths(1).price(new BigDecimal("1500.00")).description("1 Month Membership").active(true).custom(false).build(),
                MembershipPlan.builder().name("Quarterly").durationMonths(3).price(new BigDecimal("4000.00")).description("3 Month Membership").active(true).custom(false).build(),
                MembershipPlan.builder().name("Half-Yearly").durationMonths(6).price(new BigDecimal("7500.00")).description("6 Month Membership").active(true).custom(false).build(),
                MembershipPlan.builder().name("Yearly").durationMonths(12).price(new BigDecimal("14000.00")).description("12 Month Membership").active(true).custom(false).build(),
                MembershipPlan.builder().name("Custom Duration").price(BigDecimal.ZERO).description("Admin-defined custom duration").active(true).custom(true).build()
            ));
        }

        if (categoryRepository.count() == 0) {
            for (String name : List.of("Rent", "Electricity", "Staff Salaries", "Equipment Purchases", "Maintenance", "Cleaning", "Miscellaneous")) {
                categoryRepository.save(ExpenseCategory.builder().name(name).isDefault(true).build());
            }
        }

        Map<String, String[]> defaults = new LinkedHashMap<>();
        defaults.put("theme", new String[]{"dark", "Application theme: dark or light"});
        defaults.put("currency", new String[]{"INR", "Currency code"});
        defaults.put("currency_symbol", new String[]{"₹", "Currency symbol"});
        defaults.put("date_format", new String[]{"DD/MM/YYYY", "Display date format"});
        defaults.put("expiry_reminder_days", new String[]{"7", "Days before expiry to send reminder"});
        defaults.put("backup_frequency_days", new String[]{"7", "Auto backup every N days"});
        defaults.put("backup_retention_count", new String[]{"10", "Number of backups to retain"});
        defaults.put("app_name", new String[]{"ARX Gym Manager", "Application display name"});
        defaults.put("gym_name", new String[]{"ARX Fitness", "Gym name"});

        defaults.forEach((k, v) -> {
            if (settingRepository.findBySettingKey(k).isEmpty()) {
                settingRepository.save(ApplicationSetting.builder()
                    .settingKey(k).settingValue(v[0]).description(v[1]).build());
            }
        });
    }
}
