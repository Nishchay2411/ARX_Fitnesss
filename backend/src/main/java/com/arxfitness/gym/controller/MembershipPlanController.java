package com.arxfitness.gym.controller;

import com.arxfitness.gym.model.MembershipPlan;
import com.arxfitness.gym.service.MembershipPlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/membership-plans")
public class MembershipPlanController {

    @Autowired private MembershipPlanService planService;

    @GetMapping
    public ResponseEntity<?> listPlans(@RequestParam(defaultValue = "false") boolean activeOnly) {
        List<MembershipPlan> plans = activeOnly ? planService.getActivePlans() : planService.getAllPlans();
        return ResponseEntity.ok(Map.of("success", true, "data",
            plans.stream().map(this::planToMap).collect(Collectors.toList())));
    }

    @PostMapping
    public ResponseEntity<?> createPlan(@RequestBody Map<String, Object> body) {
        String name = (String) body.get("name");
        Integer months = body.get("durationMonths") != null ? Integer.parseInt(body.get("durationMonths").toString()) : null;
        Integer days   = body.get("durationDays")   != null ? Integer.parseInt(body.get("durationDays").toString())   : null;
        BigDecimal price = body.get("price") != null ? new BigDecimal(body.get("price").toString()) : BigDecimal.ZERO;
        String desc = body.get("description") != null ? body.get("description").toString() : "";
        boolean isCustom = Boolean.parseBoolean(String.valueOf(body.getOrDefault("isCustom", "false")));

        MembershipPlan plan = planService.createPlan(name, months, days, price, desc, isCustom);
        return ResponseEntity.ok(Map.of("success", true, "message", "Plan created.", "id", plan.getId()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updatePlan(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String name = (String) body.get("name");
        Integer months = body.get("durationMonths") != null ? Integer.parseInt(body.get("durationMonths").toString()) : null;
        Integer days   = body.get("durationDays")   != null ? Integer.parseInt(body.get("durationDays").toString())   : null;
        BigDecimal price = new BigDecimal(body.get("price").toString());
        String desc = body.get("description") != null ? body.get("description").toString() : "";
        planService.updatePlan(id, name, months, days, price, desc);
        return ResponseEntity.ok(Map.of("success", true, "message", "Plan updated."));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<?> togglePlan(@PathVariable Long id) {
        MembershipPlan plan = planService.togglePlanActive(id);
        return ResponseEntity.ok(Map.of("success", true, "message",
            "Plan " + (plan.isActive() ? "activated." : "deactivated.")));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deletePlan(@PathVariable Long id) {
        String msg = planService.deletePlan(id);
        return ResponseEntity.ok(Map.of("success", true, "message", msg));
    }

    private Map<String, Object> planToMap(MembershipPlan p) {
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
    }
}
