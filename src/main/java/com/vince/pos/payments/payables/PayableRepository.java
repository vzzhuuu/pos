package com.vince.pos.payments.payables;

import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.shared.DocumentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PayableRepository extends JpaRepository<Payable, Long> {

    Optional<Payable> findByPurchaseId(Long purchaseId);

    // A supplier's unpaid invoices on purchases that still count, oldest purchase first
    @EntityGraph(attributePaths = {"purchase", "supplier"})
    @Query("SELECT pb FROM Payable pb WHERE pb.supplier.id = :supplierId " +
            "AND pb.paymentStatus <> :settled AND pb.purchase.status = :posted " +
            "ORDER BY pb.purchase.date ASC, pb.id ASC")
    List<Payable> findOpenForSupplier(@Param("supplierId") Long supplierId,
                                      @Param("settled") PaymentStatus settled,
                                      @Param("posted") DocumentStatus posted);
}