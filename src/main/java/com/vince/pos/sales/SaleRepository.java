package com.vince.pos.sales;

import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.shared.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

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

    Optional<Sale> findBySaleCode(String saleCode);

    // One page of sales between two moments, optionally narrowed by text in the sale code or customer name.
    // q is always lower case, and "" means "no text filter".
    @EntityGraph(attributePaths = {"customer", "user"})   // loads the customer and user in the same query, not one by one
    @Query("SELECT s FROM Sale s LEFT JOIN s.customer c " +
            "WHERE s.date >= :from AND s.date < :to " +
            "AND (:q = '' OR LOWER(s.saleCode) LIKE CONCAT('%', :q, '%') " +
            "OR LOWER(c.name) LIKE CONCAT('%', :q, '%')) " +
            "ORDER BY s.date DESC, s.id DESC")
    Page<Sale> search(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                      @Param("q") String q, Pageable pageable);
}
