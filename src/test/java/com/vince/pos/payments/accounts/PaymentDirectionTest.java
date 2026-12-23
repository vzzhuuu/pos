package com.vince.pos.payments.accounts;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class PaymentDirectionTest {

    @Autowired PaymentMethodRepository methods;

    @Test
    void eachDirectionSaysWhichWaysItAllows() {
        assertThat(PaymentDirection.IN.allowsIn()).isTrue();
        assertThat(PaymentDirection.IN.allowsOut()).isFalse();
        assertThat(PaymentDirection.OUT.allowsIn()).isFalse();
        assertThat(PaymentDirection.OUT.allowsOut()).isTrue();
        assertThat(PaymentDirection.BOTH.allowsIn()).isTrue();
        assertThat(PaymentDirection.BOTH.allowsOut()).isTrue();
    }

    @Test
    void qrisIsReceiveOnlyAndTheOtherSeededMethodsGoBothWays() {
        assertThat(methods.findByCode("QRIS").orElseThrow().getDirection()).isEqualTo(PaymentDirection.IN);
        for (String code : new String[]{"CASH", "BANK_TRANSFER", "CHEQUE", "GIRO"}) {
            assertThat(methods.findByCode(code).orElseThrow().getDirection())
                    .as(code).isEqualTo(PaymentDirection.BOTH);
        }
    }
}