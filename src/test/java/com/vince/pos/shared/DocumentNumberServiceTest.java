package com.vince.pos.shared;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
@Import(DocumentNumberService.class)
class DocumentNumberServiceTest {

    @Autowired private DocumentNumberService numbers;

    @Test
    void countsUpWithinAMonthAndRestartsInTheNext() {
        LocalDateTime nov = LocalDateTime.of(2026, 11, 21, 10, 0);

        assertThat(numbers.nextSaleCode(nov)).isEqualTo("20261121-0001");
        assertThat(numbers.nextSaleCode(nov.plusDays(1))).isEqualTo("20261122-0002");
        assertThat(numbers.nextSaleCode(LocalDateTime.of(2026, 12, 1, 9, 0))).isEqualTo("20261201-0001");
    }

    @Test
    void receiptNumbersHaveTheirOwnCounter() {
        LocalDateTime day = LocalDateTime.of(2026, 12, 9, 10, 0);

        assertThat(numbers.nextReceiptCode(day)).isEqualTo("RCV-20261209-0001");
        assertThat(numbers.nextReceiptCode(day)).isEqualTo("RCV-20261209-0002");
        assertThat(numbers.nextSaleCode(day)).isEqualTo("20261209-0001");   // sales count separately
    }

    @Test
    void supplierPaymentNumbersHaveTheirOwnCounter() {
        LocalDateTime day = LocalDateTime.of(2026, 12, 23, 10, 0);

        assertThat(numbers.nextSupplierPaymentCode(day)).isEqualTo("PAY-20261223-0001");
        assertThat(numbers.nextSupplierPaymentCode(day)).isEqualTo("PAY-20261223-0002");
        assertThat(numbers.nextReceiptCode(day)).isEqualTo("RCV-20261223-0001");   // receipts count separately
    }
}