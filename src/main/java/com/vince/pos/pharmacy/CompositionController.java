package com.vince.pos.pharmacy;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/compositions")
public class CompositionController {

    private final CompositionService service;

    public CompositionController(CompositionService service) {
        this.service = service;
    }

    @GetMapping
    public List<Composition> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return service.list(activeOnly);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
    public Composition post(@RequestBody CompositionRequestDTO request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_PRODUCTS')")
    public Composition put(@PathVariable Long id, @RequestBody CompositionRequestDTO request) {
        return service.update(id, request);
    }
}