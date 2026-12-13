package com.vince.pos.payments.accounts;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentAccountRepository extends JpaRepository<PaymentAccount, Long> {
    List<PaymentAccount> findByActiveTrueOrderByNameAsc();
    List<PaymentAccount> findAllByOrderByNameAsc();
    List<PaymentAccount> findByPrimaryTrue();
}