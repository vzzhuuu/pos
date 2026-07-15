package com.vince.pos.controller;

import com.vince.pos.model.PaymentStatus;
import com.vince.pos.model.Product;
import com.vince.pos.model.Sale;
import com.vince.pos.model.Debt;
import com.vince.pos.repository.ProductRepository;
import com.vince.pos.repository.SaleRepository;
import com.vince.pos.repository.DebtRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class DashboardController {

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;
    private final DebtRepository debtRepository;


    public DashboardController(SaleRepository saleRepository,
                               ProductRepository productRepository,
                               DebtRepository debtRepository) {
        this.saleRepository = saleRepository;
        this.productRepository = productRepository;
        this.debtRepository = debtRepository;
    }

    @GetMapping("/today")
    public Map<String, Object> getTodayStats() {
        LocalDateTime startOfToday = LocalDateTime.now().toLocalDate().atStartOfDay();
        LocalDateTime endOfDay = startOfToday.plusDays(1);

        List<Sale> todaySales = saleRepository.findByDateBetween(startOfToday, endOfDay);

        double revenue = todaySales.stream().mapToDouble(Sale::getFinalAmount).sum();

        Map<String, Object> stats = new HashMap<>();
        stats.put("salesCount", todaySales.size());
        stats.put("revenue", revenue);
        stats.put("sales", todaySales);
        return stats;
    }

    @GetMapping("/debts")
    public List<Debt> geOutstandingDebts() {
        return debtRepository.findByPaymentStatusNot(PaymentStatus.SETTLED);
    }

    @GetMapping("/low-stock")
    public List<Product> getLowStockProducts() {
        return productRepository.findLowStockProducts();
    }
}
