package com.vince.pos.reporting;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products/{productId}/rop")
public class RopController {

    private final RopService service;

    public RopController(RopService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public RopDTO get(@PathVariable Long productId) {
        return service.ropFor(productId);
    }
}