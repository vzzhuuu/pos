package com.vince.pos.repository;

import com.vince.pos.model.ProductUnit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    ProductUnit findByProductIdAndIsBaseTrue(Long productId);
}
