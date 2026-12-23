package com.vince.pos.payments.supplierpayments;

import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableRepository;
import com.vince.pos.payments.payables.PayableService;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Reads supplier payments for the screens and printouts. Changes nothing. */
@Service
public class SupplierPaymentReadService {

    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final SupplierPaymentLineRepository lineRepository;
    private final PayableRepository payableRepository;

    public SupplierPaymentReadService(SupplierPaymentRepository paymentRepository,
                                      SupplierPaymentAllocationRepository allocationRepository,
                                      SupplierPaymentLineRepository lineRepository,
                                      PayableRepository payableRepository) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.lineRepository = lineRepository;
        this.payableRepository = payableRepository;
    }

    /** Every payment that paid part of this invoice, oldest first. */
    @Transactional(readOnly = true)
    public List<PayablePaymentDTO> paymentsForPayable(Long payableId) {
        payableRepository.findById(payableId)
                .orElseThrow(() -> new ValidationException("Invoice not found"));
        return allocationRepository.findByPayableIdOrderByIdAsc(payableId).stream().map(allocation -> {
            SupplierPayment payment = allocation.getPayment();
            List<String> methods = lineRepository.findByPaymentId(payment.getId()).stream()
                    .map(SupplierPaymentReadService::describe)
                    .toList();
            return new PayablePaymentDTO(payment.getId(), payment.getPaymentNumber(), payment.getPaidAt(),
                    allocation.getAmount(), payment.getAmount(), String.valueOf(payment.getStatus()),
                    payment.getCreatedBy(), payment.getNote(), methods);
        }).toList();
    }

    @Transactional(readOnly = true)
    public SupplierPaymentDetailDTO detail(Long paymentId) {
        SupplierPayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ValidationException("Payment not found"));
        List<SupplierPaymentDetailDTO.Invoice> invoices = allocationRepository.findByPaymentId(paymentId).stream()
                .map(this::invoice)
                .toList();
        BigDecimal remaining = invoices.stream()
                .map(SupplierPaymentDetailDTO.Invoice::remainingAfter)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<SupplierPaymentDetailDTO.Method> methods = lineRepository.findByPaymentId(paymentId).stream()
                .map(SupplierPaymentReadService::method)
                .toList();
        return new SupplierPaymentDetailDTO(payment.getId(), payment.getPaymentNumber(), payment.getPaidAt(),
                String.valueOf(payment.getStatus()),
                payment.getSupplier() == null ? null : payment.getSupplier().getId(),
                payment.getSupplier() == null ? null : payment.getSupplier().getName(),
                payment.getAmount(), payment.getCreatedBy(), payment.getNote(),
                payment.getReversedAt(), payment.getReversedBy(), payment.getReverseReason(),
                invoices, methods, remaining);
    }

    /** What the invoice looked like just before this payment: earlier payments that still count. */
    private SupplierPaymentDetailDTO.Invoice invoice(SupplierPaymentAllocation allocation) {
        Payable payable = allocation.getPayable();
        List<SupplierPaymentAllocation> earlier = allocationRepository
                .findByPayableIdOrderByIdAsc(payable.getId()).stream()
                .filter(other -> other.getId() < allocation.getId())
                .filter(other -> other.getPayment().getStatus() == DocumentStatus.POSTED)
                .toList();
        BigDecimal paidBefore = earlier.stream()
                .map(SupplierPaymentAllocation::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = payable.getAmountOwed().subtract(paidBefore).subtract(allocation.getAmount());
        return new SupplierPaymentDetailDTO.Invoice(payable.getId(), PayableService.label(payable),
                payable.getPurchase().getDate(), payable.getAmountOwed(), paidBefore, allocation.getAmount(),
                remaining, earlier.stream().map(other -> other.getPayment().getPaymentNumber()).distinct().toList());
    }

    private static SupplierPaymentDetailDTO.Method method(SupplierPaymentLine line) {
        PaymentAccount account = line.getAccount();
        return new SupplierPaymentDetailDTO.Method(line.getMethod().getName(),
                account == null ? null : account.getName(),
                account == null ? null : account.getBankName(),
                account == null ? null : account.getAccountNumber(),
                line.getToBankName(), line.getToAccountNumber(), line.getToAccountHolder(),
                line.getAmount(), line.getReference(), line.getChequeNumber(), line.getChequeDueDate());
    }

    private static String describe(SupplierPaymentLine line) {
        StringBuilder text = new StringBuilder(line.getMethod().getName());
        if (line.getAccount() != null) {
            text.append(" from ").append(line.getAccount().getName());
        }
        if (line.getToAccountNumber() != null) {
            text.append(" to ").append(line.getToBankName()).append(" ").append(line.getToAccountNumber());
        }
        if (line.getReference() != null) {
            text.append(" (ref ").append(line.getReference()).append(")");
        }
        if (line.getChequeNumber() != null) {
            text.append(" (no. ").append(line.getChequeNumber());
            if (line.getChequeDueDate() != null) {
                text.append(", due ").append(line.getChequeDueDate());
            }
            text.append(")");
        }
        return text.toString();
    }
}