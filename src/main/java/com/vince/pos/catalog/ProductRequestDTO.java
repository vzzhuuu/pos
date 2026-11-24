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
    private Integer lowStockThreshold;   // Integer/Boolean so "not sent" can be told apart from 0/false
    private Boolean available;
    private Integer leadTime;

    @Data
    public static class CategoryRef {
        private Long id;
    }
}