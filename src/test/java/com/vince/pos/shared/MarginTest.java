package com.vince.pos.shared;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MarginTest {

    @ParameterizedTest
    @CsvSource({
            "4600, 3800, 17.39",   // retail, FIFO
            "4600, 3920, 14.78",   // retail, average
            "4600, 4050, 11.96",   // retail, LIFO
            "4600, 4100, 10.87",   // retail, last purchase
            "4400, 3800, 13.64",   // wholesale
            "4000, 3800, 5.00",
            "3600, 3800, -5.56"    // below cost: negative
    })
    void marginsMatchTheOwnersExamples(String price, String hpp, String expected) {
        BigDecimal margin = Margin.percent(new BigDecimal(price), new BigDecimal(hpp));

        assertThat(margin).isEqualByComparingTo(expected);
    }

    @Test
    void theMarginAlwaysHasTwoDecimals() {
        BigDecimal margin = Margin.percent(new BigDecimal("4000"), new BigDecimal("3800"));

        assertThat(margin.scale()).isEqualTo(2);
    }

    @Test
    void aPriceAtCostHasNoMargin() {
        BigDecimal margin = Margin.percent(new BigDecimal("3800"), new BigDecimal("3800"));

        assertThat(margin).isEqualByComparingTo("0");
    }

    @Test
    void noPriceMeansNoMargin() {
        assertThat(Margin.percent(null, new BigDecimal("3800"))).isNull();
    }

    @Test
    void aPriceOfZeroMeansNoMargin() {
        assertThat(Margin.percent(BigDecimal.ZERO, new BigDecimal("3800"))).isNull();
    }

    @Test
    void noCostYetMeansNoMargin() {
        assertThat(Margin.percent(new BigDecimal("4600"), null)).isNull();
    }
}