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

    @PostMapping
    public PurchaseItem post(@RequestBody PurchaseItem purchaseItem) {
        return purchaseItemService.create(purchaseItem);
    }

    @PutMapping("/{id}")
    public PurchaseItem put(@PathVariable Long id, @RequestBody PurchaseItem purchaseItem) {
        return purchaseItemService.update(id, purchaseItem);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        purchaseItemService.delete(id);
    }
}
