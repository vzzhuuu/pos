package com.vince.pos.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

// The margin indicator on the product screens: how much of the price is left after the cost.
// Always measured against HPP live, never against HNA + PPN.
public final class Margin {

    private Margin() {
    }

    // (price - hpp) / price x 100, 2 decimals. Negative when the price is below cost.
    // Null when it cannot be worked out: no price, a price of zero or less, or no cost yet.
    public static BigDecimal percent(BigDecimal price, BigDecimal hpp) {
        if (price == null || hpp == null || price.signum() <= 0) {
            return null;
        }
        return price.subtract(hpp)
                .multiply(BigDecimal.valueOf(100))
                .divide(price, 2, RoundingMode.HALF_UP);
    }
}