package com.vince.pos.payments.supplierpayments;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.payments.SupplierPaymentVoided;
import com.vince.pos.payments.payables.PayableService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Cancels a supplier payment that was recorded by mistake. The payment stays in the history
 * (status REVERSED, its number is never reused); the invoices it paid owe the money again.
 */
@Service
public class SupplierPaymentVoidService {

    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final PayableService payableService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final ApplicationEventPublisher events;

    public SupplierPaymentVoidService(SupplierPaymentRepository paymentRepository,
                                      SupplierPaymentAllocationRepository allocationRepository,
                                      PayableService payableService, AuditService auditService,
                                      CurrentUserService currentUserService, ApplicationEventPublisher events) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.payableService = payableService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.events = events;
    }

    @Transactional
    public SupplierPaymentResult voidPayment(Long paymentId, String reason) {
        String why = reason == null ? "" : reason.trim();
        if (why.isEmpty()) {
            throw new ValidationException("Give a reason for voiding the payment");
        }
        if (why.length() > 255) {
            throw new ValidationException("The reason is too long (maximum 255 characters)");
        }
        SupplierPayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ValidationException("Payment not found"));
        if (payment.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Payment " + payment.getPaymentNumber() + " is already voided");
        }

        List<SupplierPaymentResult.Item> items = allocationRepository.findByPaymentId(paymentId).stream()
                .map(allocation -> {
                    payableService.undoPayment(allocation.getPayable(), allocation.getAmount(),
                            payment.getPaymentNumber());
                    return SupplierPaymentRecordService.item(allocation.getPayable(), allocation.getAmount());
                }).toList();

        LocalDateTime now = LocalDateTime.now();
        payment.setStatus(DocumentStatus.REVERSED);
        payment.setReversedAt(now);
        payment.setReversedBy(currentUserService.require().getUsername());
        payment.setReverseReason(why);
        paymentRepository.save(payment);

        auditService.record(AuditAction.SUPPLIER_PAYMENT_VOIDED, "SupplierPayment", paymentId, why,
                "Payment " + payment.getPaymentNumber() + " voided (" + payment.getAmount() + ")");
        events.publishEvent(new SupplierPaymentVoided(paymentId, payment.getPaymentNumber(),
                payment.getSupplier() == null ? null : payment.getSupplier().getId(), payment.getAmount(), now));
        return new SupplierPaymentResult(paymentId, payment.getPaymentNumber(), payment.getAmount(), items);
    }
}