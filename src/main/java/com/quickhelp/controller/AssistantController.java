package com.quickhelp.controller;

import com.quickhelp.dto.AssistantApplicationRequest;
import com.quickhelp.dto.AssistantProfileDto;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.AssistantService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/assistants")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @GetMapping("/approved")
    public ResponseEntity<List<AssistantProfileDto>> listApprovedAssistants() {
        return ResponseEntity.ok(assistantService.getApprovedAvailableAssistants());
    }

    @PostMapping("/apply")
    public ResponseEntity<AssistantProfileDto> submitApplication(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @RequestBody AssistantApplicationRequest req) {
        return ResponseEntity.ok(assistantService.submitOrUpdateApplication(currentUser.getId(), req));
    }

    @GetMapping("/application-status")
    public ResponseEntity<AssistantProfileDto> getApplicationStatus(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(assistantService.getMyAssistantProfile(currentUser.getId()));
    }

    @PutMapping("/availability")
    public ResponseEntity<AssistantProfileDto> updateAvailability(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestBody Map<String, Object> payload) {
        boolean available = payload.get("available") == null
                || Boolean.parseBoolean(String.valueOf(payload.get("available")));
        String schedule = payload.get("availability") != null
                ? String.valueOf(payload.get("availability")) : null;
        return ResponseEntity.ok(assistantService.updateAvailability(currentUser.getId(), available, schedule));
    }
}
