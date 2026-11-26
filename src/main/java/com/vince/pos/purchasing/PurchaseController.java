package com.vince.pos.purchasing;

import com.vince.pos.identity.ApprovalService;
import com.vince.pos.identity.Permission;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('MANAGE_PURCHASES')")
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;
    private final ApprovalService approvalService;

    public PurchaseController(PurchaseService purchaseService, ApprovalService approvalService) {
        this.purchaseService = purchaseService;
        this.approvalService = approvalService;
    }

    @GetMapping
    public List<Purchase> getAll() {
        return purchaseService.getAll();
    }

    @GetMapping("/{id}")
    public Purchase getById(@PathVariable Long id) {
        return purchaseService.getById(id);
    }

    @PostMapping("/complete")
    public Purchase createComplete(@RequestBody PurchaseRequestDTO request) {
        return purchaseService.createWithItems(request);
    }

    @PostMapping("/{id}/reverse")
    public Purchase reverse(@PathVariable Long id, @RequestBody PurchaseReverseRequestDTO request) {
        approvalService.authorise(Permission.PURCHASE_REVERSE, request.getApproval());
        return purchaseService.reversePurchase(id, request.getReason());
    }

    @PutMapping("/{id}/header")
    public Purchase editHeader(@PathVariable Long id, @RequestBody PurchaseHeaderEditDTO request) {
        return purchaseService.editHeader(id, request);
    }

    @PutMapping("/{id}/items/{itemId}/expiry")
    public Purchase correctExpiry(@PathVariable Long id, @PathVariable Long itemId,
                                  @RequestBody PurchaseExpiryEditDTO request) {
        return purchaseService.correctExpiry(id, itemId, request.getExpiryDate(), request.getReason());
    }

    @PostMapping("/{id}/items/{itemId}/cost")
    public Purchase correctCost(@PathVariable Long id, @PathVariable Long itemId,
                                @RequestBody PurchaseCostCorrectionDTO request) {
        approvalService.authorise(Permission.PURCHASE_COST_CORRECT, request.getApproval());
        return purchaseService.correctCost(id, itemId, request.getNewBuyPrice(), request.getReason());
    }
}