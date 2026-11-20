package com.vince.pos.sales;

import com.fasterxml.jackson.annotation.JsonView;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.shared.Views;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "sale_items")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaleItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sale_id")
    private Sale sale;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne
    @JoinColumn(name = "product_unit_id")
    private ProductUnit productUnit;

    @ManyToOne
    @JoinColumn(name = "batch_id")
    private ProductBatch batch;

    @JsonView(Views.Admin.class)
    private BigDecimal cost = BigDecimal.ZERO;

    private int quantity;
    private BigDecimal unitPrice = BigDecimal.ZERO;
    private BigDecimal discount = BigDecimal.ZERO;
    private BigDecimal subtotal = BigDecimal.ZERO;
}
