package com.vince.pos.audit;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ChangeListTest {

    @Test
    void recordsAChangeWithBeforeAndAfter() {
        ChangeList changes = new ChangeList().add("name", "Panadol", "Panadol Rapid");

        assertThat(changes.toString()).isEqualTo("name: Panadol -> Panadol Rapid");
        assertThat(changes.isEmpty()).isFalse();
    }

    @Test
    void leavesOutFieldsThatDidNotChange() {
        ChangeList changes = new ChangeList()
                .add("name", "Panadol", "Panadol")
                .add("unit", "box", "carton");

        assertThat(changes.toString()).isEqualTo("unit: box -> carton");
    }

    @Test
    void isEmptyWhenNothingChanged() {
        ChangeList changes = new ChangeList().add("name", "A", "A").add("leadTime", 2, 2);

        assertThat(changes.isEmpty()).isTrue();
        assertThat(changes.toString()).isEmpty();
    }

    @Test
    void treatsTwoPricesWithTheSameValueAsUnchanged() {
        ChangeList changes = new ChangeList()
                .add("priceRetail", new BigDecimal("5.0"), new BigDecimal("5.00"));

        assertThat(changes.isEmpty()).isTrue();
    }

    @Test
    void hiddenFieldsRecordThatTheyChangedButNeverTheValues() {
        ChangeList changes = new ChangeList().addHidden("taxFileNumber", "123 456 789", "987 654 321");

        assertThat(changes.toString()).isEqualTo("taxFileNumber: changed");
        assertThat(changes.toString()).doesNotContain("123").doesNotContain("987");
    }

    @Test
    void showsAMissingValueAsNone() {
        ChangeList changes = new ChangeList().add("unit", null, "box");

        assertThat(changes.toString()).isEqualTo("unit: (none) -> box");
    }
}