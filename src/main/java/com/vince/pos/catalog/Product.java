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
}
