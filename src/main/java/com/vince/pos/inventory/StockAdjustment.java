package com.vince.pos.inventory;

import com.vince.pos.catalog.Product;
import com.vince.pos.identity.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_adjustments")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockAdjustment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne
    @JoinColumn(name = "batch_id")
    private ProductBatch batch;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private int quantityChange;
    private String reason;
    private String note;
    private LocalDateTime date;
}
