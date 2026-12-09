package com.vince.pos.security;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/me")
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @PostMapping("/pin")
    @PreAuthorize("isAuthenticated()")
    public Map<String, String> setPin(@RequestBody PinRequestDTO request, Authentication authentication) {
        approvalService.setPin(authentication.getName(), request.getPassword(), request.getPin());
        return Map.of("status", "PIN saved");
    }
}