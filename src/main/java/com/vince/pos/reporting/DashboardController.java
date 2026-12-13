package com.vince.pos.reporting;

import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.catalog.Product;
import com.vince.pos.sales.Sale;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.sales.SaleRepository;
import com.vince.pos.payments.debts.DebtRepository;
import com.vince.pos.shared.DocumentStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@PreAuthorize("hasAuthority('VIEW_REPORTS')")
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

        List<Sale> todaySales = saleRepository.findByDateBetweenAndStatus(startOfToday, endOfDay, DocumentStatus.POSTED);

        BigDecimal revenue = todaySales.stream()
                .map(Sale::getFinalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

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
