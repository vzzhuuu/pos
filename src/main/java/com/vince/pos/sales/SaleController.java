package com.vince.pos.sales;

import com.vince.pos.identity.ApprovalService;
import com.vince.pos.identity.Permission;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sales")
public class SaleController {

    private final SaleService saleService;
    private final ApprovalService approvalService;

    public SaleController(SaleService saleService, ApprovalService approvalService) {
        this.saleService = saleService;
        this.approvalService = approvalService;
    }

    @GetMapping
    public List<Sale> getAll() {
        return saleService.getAll();
    }

    @GetMapping("/{id}")
    public Sale getById(@PathVariable Long id) {
        return saleService.getById(id);
    }

    @PostMapping("/complete")
    public Sale createComplete(@RequestBody SaleRequestDTO request) {
        return saleService.createWithItems(request);
    }

    @GetMapping("/{id}/return-info")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> getReturnInfo(@PathVariable Long id) {
        return saleService.getReturnInfo(id);
    }

    @PostMapping("/return")
    @PreAuthorize("isAuthenticated()")
    public Sale processReturn(@RequestBody ReturnRequestDTO request) {
        approvalService.authorise(Permission.SALE_RETURN, request.getApproval());
        return saleService.processReturn(request);
    }

    @PostMapping("/edit")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> editSale(@RequestBody EditSaleRequestDTO request) {
        approvalService.authorise(Permission.SALE_EDIT, request.getApproval());
        return saleService.editSale(request);
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> reverse(@PathVariable Long id, @RequestBody ReverseSaleRequestDTO request) {
        approvalService.authorise(Permission.SALE_REVERSE, request.getApproval());
        return saleService.reverseSale(id, request.getReason());
    }
}
