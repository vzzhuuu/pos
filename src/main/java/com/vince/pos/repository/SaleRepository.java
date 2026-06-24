package com.vince.pos.repository;

import com.vince.pos.model.Sale;
import com.vince.pos.model.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleRepository extends JpaRepository<Sale, Long> {
}
