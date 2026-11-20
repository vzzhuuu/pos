package com.vince.pos.inventory;

import com.vince.pos.catalog.Product;
import com.vince.pos.identity.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// One row per stock change. Append-only: rows are never edited or deleted.
@Entity
@Table(name = "inventory_movements")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne
    @JoinColumn(name = "batch_id")
    private ProductBatch batch;

    @Enumerated(EnumType.STRING)
    private MovementType movementType;

    private int quantityChange;
    private BigDecimal unitCost;
    private String referenceType;
    private Long referenceId;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private String note;
    private LocalDateTime createdAt = LocalDateTime.now();
}