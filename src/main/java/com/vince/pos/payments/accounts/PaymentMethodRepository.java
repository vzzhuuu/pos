package com.vince.pos.payments.accounts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, Long> {
    Optional<PaymentMethod> findByCode(String code);
    java.util.List<PaymentMethod> findByActiveTrueOrderByIdAsc();
}