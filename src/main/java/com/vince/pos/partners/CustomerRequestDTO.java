package com.vince.pos.partners;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CustomerRequestDTO {
    private String name;
    private String phone;
    private String address;
    private BigDecimal discountPercentage;   // null = not sent
    private CustomerType priceTier;
    private String taxFileNumber;            // null = leave as it is
}