package com.vince.pos.purchasing;


import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductUnit;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "purchase_items")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "purchase_id")
    private Purchase purchase;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne
    @JoinColumn(name = "product_unit_id")
    private ProductUnit productUnit;

    private int quantity;
    private BigDecimal basePrice = BigDecimal.ZERO;
    private BigDecimal supplierDiscount = BigDecimal.ZERO;
    private String discountType;
    private BigDecimal buyPrice = BigDecimal.ZERO;
    private BigDecimal tax = BigDecimal.ZERO;
    private BigDecimal subtotal = BigDecimal.ZERO;
    private LocalDateTime expiryDate;
}
