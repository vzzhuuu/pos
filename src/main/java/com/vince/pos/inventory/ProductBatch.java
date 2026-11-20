package com.vince.pos.inventory;

import com.fasterxml.jackson.annotation.JsonView;
import com.vince.pos.catalog.Product;
import com.vince.pos.purchasing.PurchaseItem;
import com.vince.pos.partners.Supplier;
import com.vince.pos.shared.Views;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "product_batches")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @ManyToOne
    @JoinColumn(name = "purchase_item_id")
    private PurchaseItem purchaseItem;

    @JsonView(Views.Admin.class)
    private BigDecimal buyPrice = BigDecimal.ZERO;

    private int quantity;
    private int quantityRemaining;
    private LocalDateTime purchaseDate;
    private LocalDateTime expiryDate;
}
