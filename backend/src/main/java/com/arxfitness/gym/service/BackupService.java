package com.arxfitness.gym.service;

import com.arxfitness.gym.exception.AppException;
import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final String APP_ID = "ARX Gym Manager";
    private static final String FORMAT_VERSION = "1.0";

    @Value("${app.backup.directory:./backups}")
    private String backupDir;

    @Autowired private DatabaseBackupRepository backupRepository;
    @Autowired private MemberRepository memberRepository;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private ExpenseCategoryRepository categoryRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ApplicationSettingRepository settingRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ActivityLogRepository activityLogRepository;
    @Autowired private ActivityLogService activityLogService;
    @Autowired private SettingsService settingsService;

    private final ObjectMapper canonicalMapper;

    public BackupService() {
        this.canonicalMapper = new ObjectMapper();
        this.canonicalMapper.registerModule(new JavaTimeModule());
        this.canonicalMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.canonicalMapper.enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        this.canonicalMapper.enable(SerializationFeature.INDENT_OUTPUT);
        // Keep "1500.00" as 1500.00 when reading, otherwise the checksum never matches on restore
        this.canonicalMapper.enable(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.canonicalMapper.enable(com.fasterxml.jackson.core.JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN);
    }

    @Transactional
    public DatabaseBackup createBackup(DatabaseBackup.BackupType type) throws Exception {
        String timestamp = LocalDateTime.now().format(FMT);
        String filename = "arx_backup_" + timestamp + ".json";

        Path dir = Paths.get(backupDir);
        Files.createDirectories(dir);
        Path outFile = dir.resolve(filename);

        DatabaseBackup record = DatabaseBackup.builder()
                .filename(filename)
                .backupType(type)
                .status(DatabaseBackup.BackupStatus.In_Progress)
                .build();
        record = backupRepository.save(record);

        try {
            Map<String, Object> data = collectBackupData();
            String dataJson = canonicalMapper.writeValueAsString(data);
            String checksum = sha256(dataJson);

            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("app", APP_ID);
            envelope.put("formatVersion", FORMAT_VERSION);
            envelope.put("createdAt", LocalDateTime.now().toString());
            envelope.put("backupType", type.name());
            envelope.put("checksum", checksum);
            envelope.put("data", data);

            byte[] bytes = canonicalMapper.writeValueAsBytes(envelope);
            Files.write(outFile, bytes);

            record.setFileSize((long) bytes.length);
            record.setStatus(DatabaseBackup.BackupStatus.Completed);
            backupRepository.save(record);

            enforceRetentionPolicy();

            activityLogService.log("Database backup created: " + filename, "Backup", record.getId(),
                "Size: " + bytes.length + " bytes, Type: " + type);
            return record;
        } catch (Exception e) {
            record.setStatus(DatabaseBackup.BackupStatus.Failed);
            backupRepository.save(record);
            log.error("Backup failed: {}", e.getMessage());
            throw e;
        }
    }

    public Path getBackupFile(Long backupId) throws Exception {
        DatabaseBackup backup = backupRepository.findById(backupId)
            .orElseThrow(() -> new AppException("Backup not found", HttpStatus.NOT_FOUND));
        Path file = Paths.get(backupDir).resolve(backup.getFilename()).normalize();
        if (!file.startsWith(Paths.get(backupDir).normalize())) {
            throw new AppException("Invalid backup file path", HttpStatus.BAD_REQUEST);
        }
        if (!Files.exists(file)) {
            throw new AppException("Backup file not found on disk", HttpStatus.NOT_FOUND);
        }
        return file;
    }

    public List<DatabaseBackup> getAllBackups() {
        return backupRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public void deleteBackupRecord(Long id) throws Exception {
        DatabaseBackup backup = backupRepository.findById(id)
            .orElseThrow(() -> new AppException("Backup record not found", HttpStatus.NOT_FOUND));
        try {
            Path file = Paths.get(backupDir).resolve(backup.getFilename()).normalize();
            if (file.startsWith(Paths.get(backupDir).normalize())) {
                Files.deleteIfExists(file);
            }
        } catch (Exception e) {
            log.warn("Could not delete backup file: {}", e.getMessage());
        }
        backupRepository.deleteById(id);
        activityLogService.log("Backup deleted: " + backup.getFilename(), "Backup", id, null);
    }

    @Transactional
    public void restoreFromBackupId(Long backupId) throws Exception {
        Path file = getBackupFile(backupId);
        byte[] bytes = Files.readAllBytes(file);
        restoreFromBytes(bytes, file.getFileName().toString());
    }

    @Transactional
    public void restoreFromUpload(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new AppException("Backup file is empty.");
        }
        String original = file.getOriginalFilename();
        if (original == null || !original.toLowerCase().endsWith(".json")) {
            throw new AppException("Only validated .json ARX backup files can be restored.");
        }
        restoreFromBytes(file.getBytes(), original);
    }

    @SuppressWarnings("unchecked")
    @Transactional
    public void restoreFromBytes(byte[] bytes, String sourceLabel) throws Exception {
        Map<String, Object> envelope;
        try {
            envelope = canonicalMapper.readValue(bytes, new TypeReference<>() {});
        } catch (Exception e) {
            throw new AppException("Backup validation failed: invalid JSON format.");
        }

        if (!APP_ID.equals(envelope.get("app")) || !FORMAT_VERSION.equals(envelope.get("formatVersion"))) {
            throw new AppException("Backup validation failed: unrecognized ARX backup format or version.");
        }

        Object dataObj = envelope.get("data");
        String providedChecksum = (String) envelope.get("checksum");
        if (!(dataObj instanceof Map<?, ?>) || providedChecksum == null || providedChecksum.isBlank()) {
            throw new AppException("Backup validation failed: missing data payload or checksum.");
        }

        // Verify cryptographic integrity before modifying existing data
        String canonicalDataJson = canonicalMapper.writeValueAsString(dataObj);
        String computedChecksum = sha256(canonicalDataJson);
        if (!computedChecksum.equalsIgnoreCase(providedChecksum)) {
            throw new AppException("Backup validation failed: checksum mismatch (file is corrupted or modified).");
        }

        Map<String, Object> data = (Map<String, Object>) dataObj;
        List<Map<String, Object>> plans = requireList(data, "membershipPlans");
        List<Map<String, Object>> categories = requireList(data, "expenseCategories");
        List<Map<String, Object>> members = requireList(data, "members");
        List<Map<String, Object>> memberships = requireList(data, "memberships");
        List<Map<String, Object>> payments = requireList(data, "payments");
        List<Map<String, Object>> expenses = requireList(data, "expenses");
        List<Map<String, Object>> settings = requireList(data, "applicationSettings");
        List<Map<String, Object>> notifications = optionalList(data, "notifications");
        List<Map<String, Object>> logs = optionalList(data, "activityLogs");

        // Pre-validate referential integrity and enums before clearing existing database records
        Set<Long> planIds = new HashSet<>();
        for (Map<String, Object> p : plans) {
            planIds.add(toLong(p.get("id"), "membershipPlans.id"));
            requireString(p.get("name"), "membershipPlans.name");
            toDecimal(p.get("price"), "membershipPlans.price");
        }

        Set<Long> catIds = new HashSet<>();
        for (Map<String, Object> c : categories) {
            catIds.add(toLong(c.get("id"), "expenseCategories.id"));
            requireString(c.get("name"), "expenseCategories.name");
        }

        Set<Long> memberIds = new HashSet<>();
        for (Map<String, Object> m : members) {
            memberIds.add(toLong(m.get("id"), "members.id"));
            requireString(m.get("fullName"), "members.fullName");
            requireString(m.get("mobileNumber"), "members.mobileNumber");
            Member.Gender.valueOf(requireString(m.get("gender"), "members.gender"));
            LocalDate.parse(requireString(m.get("joiningDate"), "members.joiningDate"));
        }

        Set<Long> membershipIds = new HashSet<>();
        for (Map<String, Object> ms : memberships) {
            membershipIds.add(toLong(ms.get("id"), "memberships.id"));
            Long mid = toLong(ms.get("memberId"), "memberships.memberId");
            if (!memberIds.contains(mid)) {
                throw new AppException("Backup validation failed: membership references missing member " + mid);
            }
            parseStatus(requireString(ms.get("status"), "memberships.status"));
            LocalDate.parse(requireString(ms.get("startDate"), "memberships.startDate"));
            LocalDate.parse(requireString(ms.get("expiryDate"), "memberships.expiryDate"));
        }

        for (Map<String, Object> pay : payments) {
            Long mid = toLong(pay.get("memberId"), "payments.memberId");
            Long msid = toLong(pay.get("membershipId"), "payments.membershipId");
            if (!memberIds.contains(mid) || !membershipIds.contains(msid)) {
                throw new AppException("Backup validation failed: payment references missing member or membership.");
            }
            Payment.PaymentMethod.valueOf(requireString(pay.get("paymentMethod"), "payments.paymentMethod"));
            parsePaymentType(requireString(pay.get("paymentType"), "payments.paymentType"));
            toDecimal(pay.get("amount"), "payments.amount");
            LocalDate.parse(requireString(pay.get("paymentDate"), "payments.paymentDate"));
        }

        for (Map<String, Object> exp : expenses) {
            requireString(exp.get("title"), "expenses.title");
            requireString(exp.get("categoryName"), "expenses.categoryName");
            toDecimal(exp.get("amount"), "expenses.amount");
            LocalDate.parse(requireString(exp.get("expenseDate"), "expenses.expenseDate"));
        }

        // Validation passed — clear existing operational tables in safe FK order
        paymentRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        expenseRepository.deleteAllInBatch();
        memberRepository.deleteAllInBatch();
        categoryRepository.deleteAllInBatch();
        planRepository.deleteAllInBatch();
        settingRepository.deleteAllInBatch();
        activityLogRepository.deleteAllInBatch();
        paymentRepository.flush();

        // Restore plans
        Map<Long, MembershipPlan> planMap = new HashMap<>();
        for (Map<String, Object> p : plans) {
            Long oldId = toLong(p.get("id"), "id");
            MembershipPlan saved = planRepository.save(MembershipPlan.builder()
                .name(String.valueOf(p.get("name")))
                .durationMonths(p.get("durationMonths") != null ? ((Number) p.get("durationMonths")).intValue() : null)
                .durationDays(p.get("durationDays") != null ? ((Number) p.get("durationDays")).intValue() : null)
                .price(toDecimal(p.get("price"), "price"))
                .description(p.get("description") != null ? String.valueOf(p.get("description")) : null)
                .active(Boolean.TRUE.equals(p.get("active")))
                .custom(Boolean.TRUE.equals(p.get("custom")))
                .build());
            planMap.put(oldId, saved);
        }

        // Restore categories
        Map<Long, ExpenseCategory> catMap = new HashMap<>();
        for (Map<String, Object> c : categories) {
            Long oldId = toLong(c.get("id"), "id");
            ExpenseCategory saved = categoryRepository.save(ExpenseCategory.builder()
                .name(String.valueOf(c.get("name")))
                .isDefault(Boolean.TRUE.equals(c.get("isDefault")))
                .build());
            catMap.put(oldId, saved);
        }

        // Restore members
        Map<Long, Member> memberMap = new HashMap<>();
        for (Map<String, Object> m : members) {
            Long oldId = toLong(m.get("id"), "id");
            Member saved = memberRepository.save(Member.builder()
                .fullName(String.valueOf(m.get("fullName")))
                .mobileNumber(String.valueOf(m.get("mobileNumber")))
                .gender(Member.Gender.valueOf(String.valueOf(m.get("gender"))))
                .joiningDate(LocalDate.parse(String.valueOf(m.get("joiningDate"))))
                .build());
            memberMap.put(oldId, saved);
        }

        // Restore memberships
        Map<Long, Membership> msMap = new HashMap<>();
        for (Map<String, Object> ms : memberships) {
            Long oldId = toLong(ms.get("id"), "id");
            Long oldMemberId = toLong(ms.get("memberId"), "memberId");
            Long oldPlanId = ms.get("planId") != null ? ((Number) ms.get("planId")).longValue() : null;
            Membership saved = membershipRepository.save(Membership.builder()
                .member(memberMap.get(oldMemberId))
                .plan(oldPlanId != null ? planMap.get(oldPlanId) : null)
                .planName(String.valueOf(ms.get("planName")))
                .planPrice(toDecimal(ms.get("planPrice"), "planPrice"))
                .startDate(LocalDate.parse(String.valueOf(ms.get("startDate"))))
                .expiryDate(LocalDate.parse(String.valueOf(ms.get("expiryDate"))))
                .status(parseStatus(String.valueOf(ms.get("status"))))
                .freezeStart(ms.get("freezeStart") != null ? LocalDate.parse(String.valueOf(ms.get("freezeStart"))) : null)
                .freezeEnd(ms.get("freezeEnd") != null ? LocalDate.parse(String.valueOf(ms.get("freezeEnd"))) : null)
                .freezeDays(ms.get("freezeDays") != null ? ((Number) ms.get("freezeDays")).intValue() : 0)
                .cancelledAt(ms.get("cancelledAt") != null ? LocalDateTime.parse(String.valueOf(ms.get("cancelledAt"))) : null)
                .cancellationNote(ms.get("cancellationNote") != null ? String.valueOf(ms.get("cancellationNote")) : null)
                .build());
            msMap.put(oldId, saved);
        }

        // Restore payments
        for (Map<String, Object> pay : payments) {
            Long oldMemberId = toLong(pay.get("memberId"), "memberId");
            Long oldMsId = toLong(pay.get("membershipId"), "membershipId");
            paymentRepository.save(Payment.builder()
                .member(memberMap.get(oldMemberId))
                .membership(msMap.get(oldMsId))
                .amount(toDecimal(pay.get("amount"), "amount"))
                .paymentDate(LocalDate.parse(String.valueOf(pay.get("paymentDate"))))
                .paymentMethod(Payment.PaymentMethod.valueOf(String.valueOf(pay.get("paymentMethod"))))
                .paymentType(parsePaymentType(String.valueOf(pay.get("paymentType"))))
                .notes(pay.get("notes") != null ? String.valueOf(pay.get("notes")) : null)
                .build());
        }

        // Restore expenses
        for (Map<String, Object> exp : expenses) {
            Long oldCatId = exp.get("categoryId") != null ? ((Number) exp.get("categoryId")).longValue() : null;
            expenseRepository.save(Expense.builder()
                .title(String.valueOf(exp.get("title")))
                .category(oldCatId != null ? catMap.get(oldCatId) : null)
                .categoryName(String.valueOf(exp.get("categoryName")))
                .amount(toDecimal(exp.get("amount"), "amount"))
                .expenseDate(LocalDate.parse(String.valueOf(exp.get("expenseDate"))))
                .description(exp.get("description") != null ? String.valueOf(exp.get("description")) : null)
                .build());
        }

        // Restore settings
        for (Map<String, Object> s : settings) {
            String key = String.valueOf(s.get("settingKey"));
            if (key.startsWith("whatsapp_")) continue;
            settingRepository.save(ApplicationSetting.builder()
                .settingKey(key)
                .settingValue(s.get("settingValue") != null ? String.valueOf(s.get("settingValue")) : null)
                .description(s.get("description") != null ? String.valueOf(s.get("description")) : null)
                .build());
        }

        // Restore notifications
        for (Map<String, Object> n : notifications) {
            Long oldMemberId = n.get("memberId") != null ? ((Number) n.get("memberId")).longValue() : null;
            notificationRepository.save(Notification.builder()
                .type(String.valueOf(n.get("type")))
                .title(String.valueOf(n.get("title")))
                .message(String.valueOf(n.get("message")))
                .member(oldMemberId != null ? memberMap.get(oldMemberId) : null)
                .read(Boolean.TRUE.equals(n.get("read")))
                .whatsappSent(Boolean.TRUE.equals(n.get("whatsappSent")))
                .whatsappStatus(n.get("whatsappStatus") != null ? String.valueOf(n.get("whatsappStatus")) : null)
                .build());
        }

        // Restore historical activity logs
        for (Map<String, Object> l : logs) {
            activityLogRepository.save(ActivityLog.builder()
                .action(String.valueOf(l.get("action")))
                .entityType(l.get("entityType") != null ? String.valueOf(l.get("entityType")) : null)
                .entityId(l.get("entityId") != null ? ((Number) l.get("entityId")).longValue() : null)
                .details(l.get("details") != null ? String.valueOf(l.get("details")) : null)
                .adminIdentity(l.get("adminIdentity") != null ? String.valueOf(l.get("adminIdentity")) : null)
                .build());
        }

        activityLogService.log("Database restored from backup: " + sourceLabel, "Backup", null,
            "Members restored: " + members.size() + ", Payments restored: " + payments.size());
    }

    private Map<String, Object> collectBackupData() {
        Map<String, Object> data = new LinkedHashMap<>();

        data.put("membershipPlans", planRepository.findAll().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("durationMonths", p.getDurationMonths());
            m.put("durationDays", p.getDurationDays());
            m.put("price", p.getPrice());
            m.put("description", p.getDescription());
            m.put("active", p.isActive());
            m.put("custom", p.isCustom());
            return m;
        }).toList());

        data.put("expenseCategories", categoryRepository.findAll().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            m.put("isDefault", c.isDefault());
            return m;
        }).toList());

        data.put("members", memberRepository.findAll().stream().map(mem -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", mem.getId());
            m.put("fullName", mem.getFullName());
            m.put("mobileNumber", mem.getMobileNumber());
            m.put("gender", mem.getGender().name());
            m.put("joiningDate", mem.getJoiningDate().toString());
            return m;
        }).toList());

        data.put("memberships", membershipRepository.findAll().stream().map(ms -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", ms.getId());
            m.put("memberId", ms.getMember().getId());
            m.put("planId", ms.getPlan() != null ? ms.getPlan().getId() : null);
            m.put("planName", ms.getPlanName());
            m.put("planPrice", ms.getPlanPrice());
            m.put("startDate", ms.getStartDate().toString());
            m.put("expiryDate", ms.getExpiryDate().toString());
            m.put("status", ms.getStatus().toString());
            m.put("freezeStart", ms.getFreezeStart() != null ? ms.getFreezeStart().toString() : null);
            m.put("freezeEnd", ms.getFreezeEnd() != null ? ms.getFreezeEnd().toString() : null);
            m.put("freezeDays", ms.getFreezeDays());
            m.put("cancelledAt", ms.getCancelledAt() != null ? ms.getCancelledAt().toString() : null);
            m.put("cancellationNote", ms.getCancellationNote());
            return m;
        }).toList());

        data.put("payments", paymentRepository.findAll().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("memberId", p.getMember().getId());
            m.put("membershipId", p.getMembership().getId());
            m.put("amount", p.getAmount());
            m.put("paymentDate", p.getPaymentDate().toString());
            m.put("paymentMethod", p.getPaymentMethod().name());
            m.put("paymentType", p.getPaymentType().toString());
            m.put("notes", p.getNotes());
            return m;
        }).toList());

        data.put("expenses", expenseRepository.findAll().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("title", e.getTitle());
            m.put("categoryId", e.getCategory() != null ? e.getCategory().getId() : null);
            m.put("categoryName", e.getCategoryName());
            m.put("amount", e.getAmount());
            m.put("expenseDate", e.getExpenseDate().toString());
            m.put("description", e.getDescription());
            return m;
        }).toList());

        data.put("applicationSettings", settingRepository.findAll().stream()
            .filter(s -> !s.getSettingKey().startsWith("whatsapp_"))
            .map(s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("settingKey", s.getSettingKey());
                m.put("settingValue", s.getSettingValue());
                m.put("description", s.getDescription());
                return m;
            }).toList());

        data.put("notifications", notificationRepository.findAll().stream().map(n -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", n.getType());
            m.put("title", n.getTitle());
            m.put("message", n.getMessage());
            m.put("memberId", n.getMember() != null ? n.getMember().getId() : null);
            m.put("read", n.isRead());
            m.put("whatsappSent", n.isWhatsappSent());
            m.put("whatsappStatus", n.getWhatsappStatus());
            return m;
        }).toList());

        data.put("activityLogs", activityLogRepository.findAll().stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("action", l.getAction());
            m.put("entityType", l.getEntityType());
            m.put("entityId", l.getEntityId());
            m.put("details", l.getDetails());
            m.put("adminIdentity", l.getAdminIdentity());
            return m;
        }).toList());

        return data;
    }

    private void enforceRetentionPolicy() {
        int retain = 10;
        try {
            retain = Math.max(1, Integer.parseInt(settingsService.getSetting("backup_retention_count", "10")));
        } catch (Exception ignored) {}

        List<DatabaseBackup> all = backupRepository.findAllByOrderByCreatedAtDesc();
        if (all.size() > retain) {
            for (int i = retain; i < all.size(); i++) {
                DatabaseBackup old = all.get(i);
                try {
                    Files.deleteIfExists(Paths.get(backupDir).resolve(old.getFilename()).normalize());
                    backupRepository.deleteById(old.getId());
                } catch (Exception ignored) {}
            }
        }
    }

    private String sha256(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> requireList(Map<String, Object> data, String key) {
        Object val = data.get(key);
        if (!(val instanceof List<?>)) {
            throw new AppException("Backup validation failed: missing section '" + key + "'.");
        }
        return (List<Map<String, Object>>) val;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> optionalList(Map<String, Object> data, String key) {
        Object val = data.get(key);
        return (val instanceof List<?>) ? (List<Map<String, Object>>) val : List.of();
    }

    private Long toLong(Object val, String field) {
        if (val instanceof Number n) return n.longValue();
        throw new AppException("Backup validation failed: invalid number for '" + field + "'.");
    }

    private BigDecimal toDecimal(Object val, String field) {
        if (val == null) throw new AppException("Backup validation failed: missing decimal '" + field + "'.");
        return new BigDecimal(String.valueOf(val));
    }

    private String requireString(Object val, String field) {
        if (val == null || String.valueOf(val).isBlank()) {
            throw new AppException("Backup validation failed: missing '" + field + "'.");
        }
        return String.valueOf(val);
    }

    private Membership.MembershipStatus parseStatus(String raw) {
        for (Membership.MembershipStatus s : Membership.MembershipStatus.values()) {
            if (s.toString().equals(raw) || s.name().equals(raw)) return s;
        }
        throw new AppException("Backup validation failed: invalid membership status '" + raw + "'.");
    }

    private Payment.PaymentType parsePaymentType(String raw) {
        for (Payment.PaymentType t : Payment.PaymentType.values()) {
            if (t.toString().equals(raw) || t.name().equals(raw)) return t;
        }
        throw new AppException("Backup validation failed: invalid payment type '" + raw + "'.");
    }
}
