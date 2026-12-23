package com.vince.pos.purchasing;

import com.vince.pos.shared.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    Optional<Purchase> findByIdempotencyKey(String idempotencyKey);

    // One page of purchases, newest first. q is lower case; "" means no supplier filter.
    @EntityGraph(attributePaths = {"supplier", "user"})
    @Query("SELECT p FROM Purchase p LEFT JOIN p.supplier s " +
            "WHERE (:unbounded = true OR (p.date >= :from AND p.date < :to)) " +
            "AND (:q = '' OR LOWER(s.name) LIKE CONCAT('%', :q, '%')) " +
            "ORDER BY p.date DESC NULLS LAST, p.id DESC")
    Page<Purchase> search(@Param("unbounded") boolean unbounded, @Param("from") LocalDateTime from,
                          @Param("to") LocalDateTime to, @Param("q") String q, Pageable pageable);

    boolean existsBySupplierIdAndSupplierInvoiceNumberIgnoreCaseAndStatusNot(
            Long supplierId, String supplierInvoiceNumber, DocumentStatus status);
}