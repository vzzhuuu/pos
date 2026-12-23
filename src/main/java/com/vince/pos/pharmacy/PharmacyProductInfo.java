package com.vince.pos.pharmacy;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "pharmacy_product_info")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PharmacyProductInfo {
    @Id
    private Long productId;   // the same number as the product's id

    @Enumerated(EnumType.STRING)
    private ProductType productType;
}