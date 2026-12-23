package com.vince.pos.partners;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierBankAccountRepository extends JpaRepository<SupplierBankAccount, Long> {
    List<SupplierBankAccount> findBySupplierIdOrderByPrimaryDescIdAsc(Long supplierId);
    List<SupplierBankAccount> findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(Long supplierId);
    List<SupplierBankAccount> findBySupplierIdAndPrimaryTrue(Long supplierId);
}