package com.vince.pos.repository;

import com.vince.pos.model.Purchase;
import com.vince.pos.model.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {
}
