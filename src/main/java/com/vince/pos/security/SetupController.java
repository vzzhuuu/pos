package com.vince.pos.security;

import com.vince.pos.identity.User;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/setup")
public class SetupController {

    private final SetupService setupService;

    public SetupController(SetupService setupService) {
        this.setupService = setupService;
    }

    @GetMapping("/status")
    public Map<String, Boolean> status() {
        return Map.of("needsSetup", setupService.needsSetup());
    }

    @PostMapping("/admin")
    public Map<String, String> createAdmin(@RequestBody SetupRequestDTO request) {
        User admin = setupService.createFirstAdmin(request.getUsername(), request.getPassword());
        return Map.of("username", admin.getUsername());
    }
}