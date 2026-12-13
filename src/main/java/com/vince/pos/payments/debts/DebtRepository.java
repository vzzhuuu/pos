package com.vince.pos.payments.debts;

import com.vince.pos.payments.receipts.OpenCustomerDTO;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.shared.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface DebtRepository extends JpaRepository<Debt, Long> {
    List<Debt>findByPaymentStatusNot(PaymentStatus status);
    java.util.Optional<Debt> findBySaleId(Long saleId);

    // One page of debts by due date (soonest first). q is lower case; "" means no customer filter.
    @EntityGraph(attributePaths = {"customer", "sale", "sale.user", "sale.customer"})
    @Query("SELECT d FROM Debt d LEFT JOIN d.customer c " +
            "WHERE (:unbounded = true OR (d.dueDate >= :from AND d.dueDate < :to)) " +
            "AND (:q = '' OR LOWER(c.name) LIKE CONCAT('%', :q, '%')) " +
            "ORDER BY d.dueDate ASC NULLS LAST, d.id ASC")
    Page<Debt> search(@Param("unbounded") boolean unbounded, @Param("from") LocalDateTime from,
                      @Param("to") LocalDateTime to, @Param("q") String q, Pageable pageable);

    // A customer's unpaid invoices on sales that still count, oldest sale first
    @EntityGraph(attributePaths = {"sale", "customer"})
    @Query("SELECT d FROM Debt d JOIN d.sale s WHERE d.customer.id = :customerId " +
            "AND d.paymentStatus <> :settled AND s.status = :posted " +
            "ORDER BY s.date ASC NULLS LAST, d.id ASC")
    List<Debt> findOpenForCustomer(@Param("customerId") Long customerId,
                                   @Param("settled") PaymentStatus settled,
                                   @Param("posted") DocumentStatus posted);

    // Who owes money, and how much
    @Query("SELECT new com.vince.pos.payments.receipts.OpenCustomerDTO(c.id, c.name, SUM(d.amountOwed - d.amountPaid), COUNT(d)) " +
            "FROM Debt d JOIN d.customer c JOIN d.sale s " +
            "WHERE d.paymentStatus <> :settled AND s.status = :posted " +
            "GROUP BY c.id, c.name ORDER BY c.name")
    List<OpenCustomerDTO> openTotalsByCustomer(@Param("settled") PaymentStatus settled,
                                               @Param("posted") DocumentStatus posted);
}
