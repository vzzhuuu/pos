package com.vince.pos.controller;

import com.vince.pos.model.Settings;
import com.vince.pos.service.SettingsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/settings")
@PreAuthorize("hasRole('ADMIN')")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public List<Settings> getAll() {
        return settingsService.getAll();
    }

    @GetMapping("/{id}")
    public Settings getById(@PathVariable Long id) {
        return settingsService.getById(id);
    }

    @PostMapping
    public Settings post(@RequestBody Settings settings) {
        return settingsService.create(settings);
    }

    @PutMapping("/{id}")
    public Settings put(@PathVariable Long id, @RequestBody Settings settings) {
        return settingsService.update(id, settings);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        settingsService.delete(id);
    }
}