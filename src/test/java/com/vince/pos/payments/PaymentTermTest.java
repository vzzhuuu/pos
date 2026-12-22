package com.vince.pos.payments;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentTermTest {

    private final LocalDateTime start = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Test
    void paidAtDeliveryIsDueAtOnce() {
        assertThat(PaymentTerm.COD.dueFrom(start)).isEqualTo(start);
    }

    @Test
    void weeklyIsDueInSevenDays() {
        assertThat(PaymentTerm.WEEKLY.dueFrom(start)).isEqualTo(start.plusDays(7));
    }

    @Test
    void monthlyIsDueInThirtyDays() {
        assertThat(PaymentTerm.MONTHLY.dueFrom(start)).isEqualTo(start.plusDays(30));
    }
}