package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.settings.CostingSettingsService;
import com.vince.pos.settings.RopMethod;
import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class RopService {

    // Recent sales decide the daily demand. The same window the reorder alerts already use.
    static final int DEMAND_WINDOW_DAYS = 14;
    private static final int DEFAULT_SAFETY_DAYS = 2;

    private final ProductRepository productRepository;
    private final SaleItemRepository saleItemRepository;
    private final SettingsRepository settingsRepository;
    private final CostingSettingsService costingSettingsService;

    public RopService(ProductRepository productRepository,
                      SaleItemRepository saleItemRepository,
                      SettingsRepository settingsRepository,
                      CostingSettingsService costingSettingsService) {
        this.productRepository = productRepository;
        this.saleItemRepository = saleItemRepository;
        this.settingsRepository = settingsRepository;
        this.costingSettingsService = costingSettingsService;
    }

    public RopDTO ropFor(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Unknown product"));
        RopMethod method = costingSettingsService.ropMethod();
        int rop = method == RopMethod.MANUAL ? product.getLowStockThreshold() : movingAverage(product);
        return new RopDTO(productId, method, rop);
    }

    // Demand during the lead time plus safety stock, both counted in days of recent average demand:
    // average daily sales x (lead time + safety days), rounded up to whole units
    private int movingAverage(Product product) {
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start = end.minusDays(DEMAND_WINDOW_DAYS);
        Long sold = saleItemRepository.quantitySoldOfProduct(product.getId(), start, end);
        long days = product.getLeadTime() + safetyDays();
        long units = (sold == null ? 0 : sold) * days;
        return (int) ((units + DEMAND_WINDOW_DAYS - 1) / DEMAND_WINDOW_DAYS);
    }

    private int safetyDays() {
        return settingsRepository.findAll().stream().findFirst()
                .map(Settings::getReorderBufferDays)
                .orElse(DEFAULT_SAFETY_DAYS);
    }
}