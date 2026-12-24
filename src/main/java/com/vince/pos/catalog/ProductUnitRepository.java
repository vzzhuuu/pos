package com.vince.pos.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    List<ProductUnit> findByProductId(Long productId);

    List<ProductUnit> findByProductIdAndUnitNameIgnoreCase(Long productId, String unitName);
}
