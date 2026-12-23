package com.vince.pos.catalog;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "products")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

    private String name;
    private String code;
    private String unit;
    private BigDecimal priceRetail = BigDecimal.ZERO;
    private BigDecimal priceWholesale = BigDecimal.ZERO;
    private int stock;
    private int lowStockThreshold;
    private boolean available = true;
    private int leadTime;
    private LocalDateTime createdAt = LocalDateTime.now();
    private BigDecimal hnaPpn;   // per base unit; null = not entered yet

    // The old 12-value constructor, so the seeders and tests keep working
    public Product(Long id, Category category, String name, String code, String unit,
                   BigDecimal priceRetail, BigDecimal priceWholesale, int stock,
                   int lowStockThreshold, boolean available, int leadTime,
                   LocalDateTime createdAt) {
        this(id, category, name, code, unit, priceRetail, priceWholesale, stock,
                lowStockThreshold, available, leadTime, createdAt, null);
    }
}
