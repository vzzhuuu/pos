package com.vince.pos.sales;

import com.vince.pos.identity.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "sale_adjustments")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaleAdjustment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sale_id")
    private Sale sale;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private String reason;
    private LocalDateTime adjustedAt = LocalDateTime.now();
}
