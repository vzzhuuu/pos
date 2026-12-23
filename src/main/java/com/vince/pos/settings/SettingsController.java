package com.vince.pos.settings;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/settings")
@PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
public class SettingsController {

    private final SettingsService settingsService;
    private final CostingSettingsService costingSettingsService;

    public SettingsController(SettingsService settingsService,
                              CostingSettingsService costingSettingsService) {
        this.settingsService = settingsService;
        this.costingSettingsService = costingSettingsService;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public List<Settings> getAll() {
        return settingsService.getAll();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public Settings getById(@PathVariable Long id) {
        return settingsService.getById(id);
    }

    @PutMapping("/{id}")
    public Settings put(@PathVariable Long id, @RequestBody Settings settings) {
        return settingsService.update(id, settings);
    }

    @PutMapping("/{id}/costing")
    public Settings putCosting(@PathVariable Long id, @RequestBody CostingSettingsRequestDTO request) {
        return costingSettingsService.update(id, request);
    }
}