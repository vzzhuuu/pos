package com.vince.pos.repository;

import com.vince.pos.model.SaleAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleAdjustmentRepository extends JpaRepository<SaleAdjustment, Long> {
}
