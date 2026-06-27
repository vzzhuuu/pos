package com.vince.pos.repository;

import com.vince.pos.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Query("SELECT p FROM Product p WHERE p.stock < p.lowStockThreshold AND p.available = true")
    List<Product> findLowStockProducts();
}
