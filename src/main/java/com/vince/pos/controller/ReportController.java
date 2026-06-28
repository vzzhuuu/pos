package com.vince.pos.controller;

import com.vince.pos.model.Sale;
import com.vince.pos.repository.SaleRepository;
import com.vince.pos.repository.SaleItemRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;

    public ReportController(SaleRepository saleRepository, SaleItemRepository saleItemRepository) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
    }

    @GetMapping("/sales")
    public List<Sale> getSalesByPeriod(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return saleRepository.findByDateBetween(start, end);
    }
}
