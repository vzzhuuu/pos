package com.vince.pos.sales;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sales")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @GetMapping
    public List<Sale> getAll() {
        return saleService.getAll();
    }

    @GetMapping("/{id}")
    public Sale getById(@PathVariable Long id) {
        return saleService.getById(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public Sale post(@RequestBody Sale sale) {
        return saleService.create(sale);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Sale put(@PathVariable Long id, @RequestBody Sale sale) {
        return saleService.update(id, sale);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable Long id) {
        saleService.delete(id);
    }

    @PostMapping("/complete")
    public Sale createComplete(@RequestBody SaleRequestDTO request) {
        return saleService.createWithItems(request);
    }

    @GetMapping("/{id}/return-info")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> getReturnInfo(@PathVariable Long id) {
        return saleService.getReturnInfo(id);
    }

    @PostMapping("/return")
    @PreAuthorize("hasRole('ADMIN')")
    public Sale processReturn(@RequestBody ReturnRequestDTO request) {
        return saleService.processReturn(request);
    }

    @PostMapping("/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public Sale editSale(@RequestBody EditSaleRequestDTO request) {
        return saleService.editSale(request);
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> reverse(@PathVariable Long id, @RequestBody ReverseSaleRequestDTO request) {
        return saleService.reverseSale(id, request.getReason());
    }
}
