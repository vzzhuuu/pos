package com.vince.pos.sales;

import com.vince.pos.shared.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {
    List<Sale> findByDateBetweenAndStatus(LocalDateTime start, LocalDateTime end, DocumentStatus status);

    @Query("SELECT MAX(s.saleCode) FROM Sale s WHERE s.date >= :start AND s.date < :end")
    String getMaxSaleCodeThisMonth(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT s.customer.name, COUNT(s), SUM(s.finalAmount) FROM Sale s " +
            "WHERE s.date BETWEEN :start AND :end " +
            "AND s.status = com.vince.pos.shared.DocumentStatus.POSTED AND s.customer IS NOT NULL " +
            "GROUP BY s.customer.id")
    List<Object[]> getSalesByCustomer(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT s FROM Sale s " +
            "WHERE s.date BETWEEN :start AND :end " +
            "AND s.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "AND (:customerId IS NULL OR s.customer.id = :customerId) " +
            "AND (:paymentStatus IS NULL OR s.paymentStatus = :paymentStatus)")
    List<Sale> getFilteredSales(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("customerId") Long customerId,
            @Param("paymentStatus") PaymentStatus paymentStatus
    );

    Optional<Sale> findByIdempotencyKey(String idempotencyKey);
}
