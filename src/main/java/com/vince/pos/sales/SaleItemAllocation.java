package com.vince.pos.sales;

import com.vince.pos.inventory.ProductBatch;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

// Records how much of a sale line came from which batch, and what that stock cost.
@Entity
@Table(name = "sale_item_allocations")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaleItemAllocation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sale_item_id")
    private SaleItem saleItem;

    @ManyToOne
    @JoinColumn(name = "batch_id")
    private ProductBatch batch;

    private int quantity;
    private BigDecimal unitCost;

    // No batch means the stock was sold before its purchase was entered
    public boolean isCostPending() {
        return batch == null;
    }
}