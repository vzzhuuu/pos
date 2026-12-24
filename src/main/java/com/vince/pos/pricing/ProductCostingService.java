package com.vince.pos.pricing;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.inventory.HppService;
import com.vince.pos.settings.CostingSettingsService;
import com.vince.pos.settings.HppMethod;
import com.vince.pos.shared.Margin;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class ProductCostingService {

    private final ProductRepository productRepository;
    private final HppService hppService;
    private final CostingSettingsService costingSettingsService;

    public ProductCostingService(ProductRepository productRepository,
                                 HppService hppService,
                                 CostingSettingsService costingSettingsService) {
        this.productRepository = productRepository;
        this.hppService = hppService;
        this.costingSettingsService = costingSettingsService;
    }

    public ProductCostingDTO costing(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Unknown product"));
        HppMethod method = costingSettingsService.hppMethod();
        BigDecimal hppLive = hppService.hppLive(productId, method);
        BigDecimal retailMargin = Margin.percent(product.getPriceRetail(), hppLive);
        return new ProductCostingDTO(productId, method, product.getHnaPpn(),
                product.getPriceRetail(), hppLive, retailMargin);
    }
}