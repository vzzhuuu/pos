package com.vince.pos.sales;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('VIEW_AUDIT_LOG')")
@RequestMapping("/api/sale_adjustments")
public class SaleAdjustmentController {
    private final SaleAdjustmentService saleAdjustmentService;

    public SaleAdjustmentController(SaleAdjustmentService saleAdjustmentService) {
        this.saleAdjustmentService = saleAdjustmentService;
    }

    @GetMapping
    public List<SaleAdjustment> getAll() {
        return saleAdjustmentService.getAll();
    }

    @GetMapping("/{id}")
    public SaleAdjustment getById(@PathVariable Long id) {
        return saleAdjustmentService.getById(id);
    }

}
