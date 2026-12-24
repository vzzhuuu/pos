package com.vince.pos.pricing;

import com.vince.pos.settings.HppMethod;

import java.math.BigDecimal;

// The numbers for tab 2 of the product form. All per base unit.
// hppLive and retailMargin are null when the product was never bought, or has no price.
public record ProductCostingDTO(Long productId,
                                HppMethod hppMethod,
                                BigDecimal hnaPpn,
                                BigDecimal priceRetail,
                                BigDecimal hppLive,
                                BigDecimal retailMargin) {
}