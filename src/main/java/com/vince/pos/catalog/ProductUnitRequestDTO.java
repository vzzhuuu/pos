package com.vince.pos.catalog;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductUnitRequestDTO {
    private ProductRef product;
    private String unitName;
    private Integer conversionFactor;   // null on update = leave it as it is
    private BigDecimal overridePrice;   // null = no override: the price is calculated from the product

    @Data
    public static class ProductRef {
        private Long id;
    }
}