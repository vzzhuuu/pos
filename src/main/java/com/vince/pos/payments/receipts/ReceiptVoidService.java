package com.vince.pos.payments.receipts;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.payments.PaymentVoided;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Cancels a receipt that was recorded by mistake. The receipt stays in the history (status REVERSED,
 * its number is never reused); the invoices it paid owe the money again.
 */
@Service
public class ReceiptVoidService {

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final CustomerCreditRepository creditRepository;
    private final DebtService debtService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final ApplicationEventPublisher events;

    public ReceiptVoidService(PaymentRepository paymentRepository,
                              PaymentAllocationRepository allocationRepository,
                              CustomerCreditRepository creditRepository,
                              DebtService debtService, AuditService auditService,
                              CurrentUserService currentUserService, ApplicationEventPublisher events) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.creditRepository = creditRepository;
        this.debtService = debtService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.events = events;
    }

    @Transactional
    public VoidReceiptResult voidReceipt(Long paymentId, String reason) {
        String why = reason == null ? "" : reason.trim();
        if (why.isEmpty()) {
            throw new ValidationException("Give a reason for voiding the receipt");
        }
        if (why.length() > 255) {
            throw new ValidationException("The reason is too long (maximum 255 characters)");
        }
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ValidationException("Receipt not found"));
        if (payment.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("Receipt " + payment.getReceiptNumber() + " is already voided");
        }

        // An advance kept from this receipt goes with it, but only while nobody has used it yet
        List<CustomerCredit> credits = creditRepository.findByPaymentId(paymentId);
        for (CustomerCredit credit : credits) {
            if (credit.getUsed().signum() > 0) {
                throw new ValidationException("Part of the advance from this receipt was already used, "
                        + "so it can't be voided");
            }
        }
        creditRepository.deleteAll(credits);

        List<ReceiptResult.Item> items = allocationRepository.findByPaymentId(paymentId).stream().map(allocation -> {
            Debt debt = allocation.getDebt();
            debtService.undoPayment(debt, allocation.getAmount(), payment.getReceiptNumber());
            return new ReceiptResult.Item(debt.getId(), debt.getSale().getSaleCode(), allocation.getAmount(),
                    debt.getAmountOwed().subtract(debt.getAmountPaid()), String.valueOf(debt.getPaymentStatus()));
        }).toList();

        LocalDateTime now = LocalDateTime.now();
        payment.setStatus(DocumentStatus.REVERSED);
        payment.setReversedAt(now);
        payment.setReversedBy(currentUserService.require().getUsername());
        payment.setReverseReason(why);
        paymentRepository.save(payment);

        auditService.record(AuditAction.PAYMENT_VOIDED, "Payment", paymentId, why,
                "Receipt " + payment.getReceiptNumber() + " voided (" + payment.getAmount() + ")");
        events.publishEvent(new PaymentVoided(paymentId, payment.getReceiptNumber(),
                payment.getCustomer() == null ? null : payment.getCustomer().getId(), payment.getAmount(), now));

        return new VoidReceiptResult(paymentId, payment.getReceiptNumber(), payment.getAmount(), items);
    }
}
