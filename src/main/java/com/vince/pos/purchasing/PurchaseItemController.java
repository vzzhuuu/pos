package com.vince.pos.purchasing;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('MANAGE_PURCHASES')")
@RequestMapping("/api/purchase_items")
public class PurchaseItemController {

    private final PurchaseItemService purchaseItemService;

    public PurchaseItemController(PurchaseItemService purchaseItemService) {
        this.purchaseItemService = purchaseItemService;
    }

    @GetMapping
    public List<PurchaseItem> getAll() {
        return purchaseItemService.getAll();
    }

    @GetMapping("/{id}")
    public PurchaseItem getById(@PathVariable Long id) {
        return purchaseItemService.getById(id);
    }

    @GetMapping("/purchase/{purchaseId}")
    public List<PurchaseItem> getByPurchase(@PathVariable Long purchaseId) {
        return purchaseItemService.getByPurchaseId(purchaseId);
    }
}