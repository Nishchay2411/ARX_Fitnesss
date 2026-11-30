package com.arxfitness.gym.controller;

import com.arxfitness.gym.dto.FinanceDTOs;
import com.arxfitness.gym.model.*;
import com.arxfitness.gym.service.*;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/finance")
public class FinanceController {

    @Autowired private FinanceService financeService;
    @Autowired private ReportService reportService;

    @GetMapping("/stats")
    public ResponseEntity<?> getDashboardStats() {
        return ResponseEntity.ok(Map.of("success", true, "data", financeService.getDashboardStats()));
    }

    @GetMapping("/chart/{year}")
    public ResponseEntity<?> getChartData(@PathVariable int year) {
        return ResponseEntity.ok(Map.of("success", true, "data", financeService.getMonthlyChartData(year)));
    }

    @GetMapping("/payments")
    public ResponseEntity<?> listPayments() {
        List<Payment> payments = financeService.getAllPayments();
        return ResponseEntity.ok(Map.of("success", true, "data", payments.stream().map(this::paymentToMap).collect(Collectors.toList())));
    }

    @GetMapping("/payments/member/{memberId}")
    public ResponseEntity<?> memberPayments(@PathVariable Long memberId) {
        List<Payment> payments = financeService.getPaymentsByMember(memberId);
        return ResponseEntity.ok(Map.of("success", true, "data", payments.stream().map(this::paymentToMap).collect(Collectors.toList())));
    }

    @PutMapping("/payments/{id}")
    public ResponseEntity<?> updatePayment(@PathVariable Long id,
                                           @Valid @RequestBody FinanceDTOs.UpdatePaymentRequest req) {
        financeService.updatePayment(id, req);
        return ResponseEntity.ok(Map.of("success", true, "message", "Payment updated successfully."));
    }

    @GetMapping("/expenses")
    public ResponseEntity<?> listExpenses(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        LocalDate parsedDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : null;
        List<Expense> expenses = financeService.getFilteredExpenses(period, parsedDate, year, month);
        return ResponseEntity.ok(Map.of("success", true, "data", expenses.stream().map(this::expenseToMap).collect(Collectors.toList())));
    }

    @PostMapping("/expenses")
    public ResponseEntity<?> addExpense(@Valid @RequestBody FinanceDTOs.CreateExpenseRequest req) {
        Expense e = financeService.addExpense(req);
        return ResponseEntity.ok(Map.of("success", true, "message", "Expense recorded.", "expenseId", e.getId()));
    }

    @PutMapping("/expenses/{id}")
    public ResponseEntity<?> updateExpense(@PathVariable Long id,
                                           @Valid @RequestBody FinanceDTOs.UpdateExpenseRequest req) {
        financeService.updateExpense(id, req);
        return ResponseEntity.ok(Map.of("success", true, "message", "Expense updated."));
    }

    @DeleteMapping("/expenses/{id}")
    public ResponseEntity<?> deleteExpense(@PathVariable Long id) {
        financeService.deleteExpense(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Expense deleted."));
    }

    @GetMapping("/expense-categories")
    public ResponseEntity<?> listCategories() {
        return ResponseEntity.ok(Map.of("success", true, "data", financeService.getAllCategories().stream().map(c ->
            Map.of("id", c.getId(), "name", c.getName(), "isDefault", c.isDefault())
        ).collect(Collectors.toList())));
    }

    @PostMapping("/expense-categories")
    public ResponseEntity<?> createCategory(@RequestBody Map<String, String> body) {
        ExpenseCategory cat = financeService.createCategory(body.get("name"));
        return ResponseEntity.ok(Map.of("success", true, "message", "Category created.", "id", cat.getId()));
    }

    @DeleteMapping("/expense-categories/{id}")
    public ResponseEntity<?> deleteCategory(@PathVariable Long id) {
        financeService.deleteCategory(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Category deleted."));
    }

    @SuppressWarnings("unchecked")
    @GetMapping("/reports/preview")
    public ResponseEntity<?> previewReport(
            @RequestParam(defaultValue = "monthly") String period,
            @RequestParam(required = false) String date) {
        LocalDate reportDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : LocalDate.now();
        Map<String, Object> raw = financeService.generateReportData(period, reportDate);
        List<Payment> payments = (List<Payment>) raw.get("payments");
        List<Expense> expenses = (List<Expense>) raw.get("expenses");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("period", raw.get("period"));
        payload.put("totalRevenue", raw.get("totalRevenue"));
        payload.put("totalExpenses", raw.get("totalExpenses"));
        payload.put("totalProfit", raw.get("totalProfit"));
        payload.put("generatedAt", raw.get("generatedAt"));
        payload.put("payments", payments.stream().map(this::paymentToMap).collect(Collectors.toList()));
        payload.put("expenses", expenses.stream().map(this::expenseToMap).collect(Collectors.toList()));
        return ResponseEntity.ok(Map.of("success", true, "data", payload));
    }

    @GetMapping("/reports/pdf")
    public ResponseEntity<byte[]> downloadPdf(
            @RequestParam(defaultValue = "monthly") String period,
            @RequestParam(required = false) String date) throws Exception {
        LocalDate reportDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : LocalDate.now();
        Map<String, Object> data = financeService.generateReportData(period, reportDate);
        byte[] pdf = reportService.generatePdfReport(data);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"arx_report_" + period + "_" + reportDate + ".pdf\"")
            .body(pdf);
    }

    @GetMapping("/reports/excel")
    public ResponseEntity<byte[]> downloadExcel(
            @RequestParam(defaultValue = "monthly") String period,
            @RequestParam(required = false) String date) throws Exception {
        LocalDate reportDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : LocalDate.now();
        Map<String, Object> data = financeService.generateReportData(period, reportDate);
        byte[] excel = reportService.generateExcelReport(data);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"arx_report_" + period + "_" + reportDate + ".xlsx\"")
            .body(excel);
    }

    private Map<String, Object> paymentToMap(Payment p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("memberName", p.getMember().getFullName());
        m.put("memberId", p.getMember().getId());
        m.put("planName", p.getMembership().getPlanName());
        m.put("amount", p.getAmount());
        m.put("paymentDate", p.getPaymentDate());
        m.put("paymentMethod", p.getPaymentMethod().name());
        m.put("paymentType", p.getPaymentType().toString());
        m.put("notes", p.getNotes());
        return m;
    }

    private Map<String, Object> expenseToMap(Expense e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("title", e.getTitle());
        m.put("categoryId", e.getCategory() != null ? e.getCategory().getId() : null);
        m.put("categoryName", e.getCategoryName());
        m.put("amount", e.getAmount());
        m.put("expenseDate", e.getExpenseDate());
        m.put("description", e.getDescription());
        return m;
    }
}
