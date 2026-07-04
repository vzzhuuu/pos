package com.vince.pos.controller;

import com.vince.pos.dto.EditSaleRequestDTO;
import com.vince.pos.dto.ReturnRequestDTO;
import com.vince.pos.dto.SaleRequestDTO;
import com.vince.pos.model.Sale;
import com.vince.pos.model.SaleItem;
import com.vince.pos.service.SaleService;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping
    public Sale post(@RequestBody Sale sale) {
        return saleService.create(sale);
    }

    @PutMapping("/{id}")
    public Sale put(@PathVariable Long id, @RequestBody Sale sale) {
        return saleService.update(id, sale);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        saleService.delete(id);
    }

    @PostMapping("/complete")
    public Sale createComplete(@RequestBody SaleRequestDTO request) {
        return saleService.createWithItems(request);
    }

    @GetMapping("/{id}/return-info")
    public Map<String, Object> getReturnInfo(@PathVariable Long id) {
        return saleService.getReturnInfo(id);
    }

    @PostMapping("/return")
    public Sale processReturn(@RequestBody ReturnRequestDTO request) {
        return saleService.processReturn(request);
    }

    @PostMapping("/edit")
    public Sale editSale(@RequestBody EditSaleRequestDTO request) {
        return saleService.editSale(request);
    }
}
