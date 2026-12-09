package com.vince.pos.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SaleCodesTest {

    @Test
    void aFirstCorrectionAddsR1() {
        assertThat(SaleCodes.nextRevision("20261209-0001")).isEqualTo("20261209-0001-R1");
    }

    @Test
    void correctingACorrectionCountsUp() {
        assertThat(SaleCodes.nextRevision("20261209-0001-R1")).isEqualTo("20261209-0001-R2");
        assertThat(SaleCodes.nextRevision("20261209-0001-R9")).isEqualTo("20261209-0001-R10");
    }
}