package com.vince.pos.catalog;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductRequestDTO {
    private CategoryRef category;
    private String name;
    private String unit;
    private BigDecimal priceRetail;
    private BigDecimal priceWholesale;
    private Integer lowStockThreshold;
    private Boolean available;
    private Integer leadTime;
    private BigDecimal hnaPpn;

    @Data
    public static class CategoryRef {
        private Long id;
    }
}