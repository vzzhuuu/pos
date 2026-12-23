package com.vince.pos.payments.accounts;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaymentMethodControllerTest {

    private PaymentMethod method(String code, PaymentDirection direction) {
        PaymentMethod m = new PaymentMethod();
        m.setCode(code);
        m.setDirection(direction);
        return m;
    }

    @Test
    void theDirectionFilterKeepsOnlyMethodsUsableThatWay() {
        PaymentMethodRepository repository = mock(PaymentMethodRepository.class);
        when(repository.findByActiveTrueOrderByIdAsc()).thenReturn(List.of(
                method("CASH", PaymentDirection.BOTH),
                method("QRIS", PaymentDirection.IN),
                method("PAYOUT", PaymentDirection.OUT)));
        PaymentMethodController controller = new PaymentMethodController(repository);

        assertThat(controller.getActive(null)).extracting(PaymentMethod::getCode)
                .containsExactly("CASH", "QRIS", "PAYOUT");
        assertThat(controller.getActive(PaymentDirection.IN)).extracting(PaymentMethod::getCode)
                .containsExactly("CASH", "QRIS");
        assertThat(controller.getActive(PaymentDirection.OUT)).extracting(PaymentMethod::getCode)
                .containsExactly("CASH", "PAYOUT");
    }
}