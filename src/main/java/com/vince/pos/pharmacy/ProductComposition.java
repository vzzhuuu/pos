package com.vince.pos.pharmacy;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// One line of "this product has this composition". Plain ids, so pharmacy
// does not tie itself to the Product class.
@Entity
@Table(name = "product_compositions")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductComposition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long productId;
    private Long compositionId;
}