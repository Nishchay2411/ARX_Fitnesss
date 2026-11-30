package com.arxfitness.gym.controller;

import com.arxfitness.gym.dto.MemberDTOs;
import com.arxfitness.gym.model.*;
import com.arxfitness.gym.repository.*;
import com.arxfitness.gym.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/members")
public class MemberController {

    @Autowired private MemberService memberService;
    @Autowired private MembershipRepository membershipRepository;

    @PostMapping
    public ResponseEntity<?> registerMember(@Valid @RequestBody MemberDTOs.CreateMemberRequest req) {
        Member member = memberService.registerMember(req);
        return ResponseEntity.ok(Map.of("success", true,
            "message", "Member registered successfully.",
            "memberId", member.getId()));
    }

    @GetMapping
    public ResponseEntity<?> listMembers(@RequestParam(required = false) String search) {
        List<Member> members = memberService.searchMembers(search);
        List<Map<String, Object>> result = members.stream().map(this::buildMemberSummary).collect(Collectors.toList());
        return ResponseEntity.ok(Map.of("success", true, "data", result));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getMember(@PathVariable Long id) {
        Member member = memberService.getMemberOrThrow(id);
        List<Membership> memberships = memberService.getMemberMemberships(id);
        Map<String, Object> resp = buildMemberSummary(member);
        resp.put("memberships", memberships.stream().map(this::buildMembershipMap).collect(Collectors.toList()));
        return ResponseEntity.ok(Map.of("success", true, "data", resp));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateMember(@PathVariable Long id,
                                          @Valid @RequestBody MemberDTOs.UpdateMemberRequest req) {
        memberService.updateMember(id, req);
        return ResponseEntity.ok(Map.of("success", true, "message", "Member updated successfully."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteMember(@PathVariable Long id) {
        memberService.deleteMember(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "Member deleted."));
    }

    @PostMapping("/{id}/renew")
    public ResponseEntity<?> renewMembership(@PathVariable Long id,
                                             @Valid @RequestBody MemberDTOs.RenewMembershipRequest req) {
        Membership ms = memberService.renewMembership(id, req);
        return ResponseEntity.ok(Map.of("success", true,
            "message", "Membership renewed until " + ms.getExpiryDate(),
            "membershipId", ms.getId()));
    }

    @PostMapping("/{id}/freeze")
    public ResponseEntity<?> freezeMembership(@PathVariable Long id,
                                              @Valid @RequestBody MemberDTOs.FreezeMembershipRequest req) {
        Membership ms = memberService.freezeMembership(id, req.getFreezeDays());
        return ResponseEntity.ok(Map.of("success", true,
            "message", "Membership frozen for " + req.getFreezeDays() + " days. New expiry: " + ms.getExpiryDate()));
    }

    @PostMapping("/{id}/unfreeze")
    public ResponseEntity<?> unfreezeMembership(@PathVariable Long id) {
        Membership ms = memberService.unfreezeMembership(id);
        return ResponseEntity.ok(Map.of("success", true,
            "message", "Membership unfrozen. Status: " + ms.getStatus() + ", Expiry: " + ms.getExpiryDate()));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<?> cancelMembership(@PathVariable Long id,
                                              @RequestBody(required = false) MemberDTOs.CancelMembershipRequest req) {
        String note = req != null ? req.getCancellationNote() : null;
        memberService.cancelMembership(id, note);
        return ResponseEntity.ok(Map.of("success", true, "message", "Membership cancelled."));
    }

    @GetMapping("/status/expiring-soon")
    public ResponseEntity<?> getExpiringSoon(@RequestParam(required = false) String search) {
        int days = memberService.getReminderDays();
        List<Membership> list = membershipRepository.findLatestExpiringSoon(
            List.of(Membership.MembershipStatus.Active, Membership.MembershipStatus.Expiring_Soon),
            LocalDate.now(),
            LocalDate.now().plusDays(days)
        );
        return ResponseEntity.ok(Map.of("success", true, "data", filterAndMap(list, search)));
    }

    @GetMapping("/status/expired")
    public ResponseEntity<?> getExpired(@RequestParam(required = false) String search) {
        List<Membership> list = membershipRepository.findLatestByStatus(Membership.MembershipStatus.Expired);
        return ResponseEntity.ok(Map.of("success", true, "data", filterAndMap(list, search)));
    }

    @GetMapping("/status/cancelled")
    public ResponseEntity<?> getCancelled(@RequestParam(required = false) String search) {
        List<Membership> list = membershipRepository.findLatestCancelled(Membership.MembershipStatus.Cancelled);
        return ResponseEntity.ok(Map.of("success", true, "data", filterAndMap(list, search)));
    }

    @GetMapping("/status/frozen")
    public ResponseEntity<?> getFrozen(@RequestParam(required = false) String search) {
        List<Membership> list = membershipRepository.findLatestByStatus(Membership.MembershipStatus.Frozen);
        return ResponseEntity.ok(Map.of("success", true, "data", filterAndMap(list, search)));
    }

    @GetMapping("/status/active")
    public ResponseEntity<?> getActive(@RequestParam(required = false) String search) {
        List<Membership> list = membershipRepository.findLatestByStatuses(
            List.of(Membership.MembershipStatus.Active, Membership.MembershipStatus.Expiring_Soon)
        );
        return ResponseEntity.ok(Map.of("success", true, "data", filterAndMap(list, search)));
    }

    private List<Map<String, Object>> filterAndMap(List<Membership> list, String search) {
        String q = search != null ? search.trim().toLowerCase() : "";
        return list.stream()
            .filter(ms -> q.isEmpty() || ms.getMember().getFullName().toLowerCase().contains(q))
            .map(this::buildMembershipMap)
            .collect(Collectors.toList());
    }

    private Map<String, Object> buildMemberSummary(Member m) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", m.getId());
        map.put("fullName", m.getFullName());
        map.put("mobileNumber", m.getMobileNumber());
        map.put("gender", m.getGender().name());
        map.put("joiningDate", m.getJoiningDate());
        map.put("createdAt", m.getCreatedAt());

        membershipRepository.findTopByMemberOrderByIdDesc(m).ifPresent(ms -> {
            map.put("currentStatus", ms.getStatus().toString());
            map.put("membershipExpiry", ms.getExpiryDate());
            map.put("activeMembershipId", ms.getId());
            map.put("planName", ms.getPlanName());
        });
        return map;
    }

    private Map<String, Object> buildMembershipMap(Membership ms) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", ms.getId());
        map.put("memberId", ms.getMember().getId());
        map.put("memberName", ms.getMember().getFullName());
        map.put("memberMobile", ms.getMember().getMobileNumber());
        map.put("gender", ms.getMember().getGender().name());
        map.put("joiningDate", ms.getMember().getJoiningDate());
        map.put("planName", ms.getPlanName());
        map.put("planPrice", ms.getPlanPrice());
        map.put("startDate", ms.getStartDate());
        map.put("expiryDate", ms.getExpiryDate());
        map.put("status", ms.getStatus().toString());
        map.put("freezeDays", ms.getFreezeDays());
        map.put("freezeStart", ms.getFreezeStart());
        map.put("freezeEnd", ms.getFreezeEnd());
        map.put("cancelledAt", ms.getCancelledAt());
        map.put("cancellationNote", ms.getCancellationNote());
        return map;
    }
}
