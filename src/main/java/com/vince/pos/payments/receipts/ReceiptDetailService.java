package com.vince.pos.payments.receipts;

import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Reads one receipt with everything needed to print it. Changes nothing. */
@Service
public class ReceiptDetailService {

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentLineRepository lineRepository;

    public ReceiptDetailService(PaymentRepository paymentRepository,
                                PaymentAllocationRepository allocationRepository,
                                PaymentLineRepository lineRepository) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.lineRepository = lineRepository;
    }

    @Transactional(readOnly = true)
    public ReceiptDetailDTO detail(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ValidationException("Receipt not found"));

        List<ReceiptDetailDTO.Invoice> invoices = allocationRepository.findByPaymentId(paymentId).stream()
                .map(this::invoice)
                .toList();
        BigDecimal remaining = invoices.stream()
                .map(ReceiptDetailDTO.Invoice::remainingAfter)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ReceiptDetailDTO.Method> methods = lineRepository.findByPaymentId(paymentId).stream()
                .map(ReceiptDetailService::method)
                .toList();

        return new ReceiptDetailDTO(payment.getId(), payment.getReceiptNumber(), payment.getPaidAt(),
                String.valueOf(payment.getStatus()),
                payment.getCustomer() == null ? null : payment.getCustomer().getId(),
                payment.getCustomer() == null ? null : payment.getCustomer().getName(),
                payment.getAmount(), payment.getCreatedBy(), payment.getNote(), invoices, methods, remaining);
    }

    /** What the invoice looked like just before this receipt: earlier receipts that still count. */
    private ReceiptDetailDTO.Invoice invoice(PaymentAllocation allocation) {
        Debt debt = allocation.getDebt();
        List<PaymentAllocation> earlier = allocationRepository.findByDebtIdOrderByIdAsc(debt.getId()).stream()
                .filter(other -> other.getId() < allocation.getId())
                .filter(other -> other.getPayment().getStatus() == DocumentStatus.POSTED)
                .toList();
        BigDecimal paidBefore = earlier.stream()
                .map(PaymentAllocation::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = debt.getAmountOwed().subtract(paidBefore).subtract(allocation.getAmount());

        return new ReceiptDetailDTO.Invoice(debt.getId(), debt.getSale().getSaleCode(), debt.getSale().getDate(),
                debt.getAmountOwed(), paidBefore, allocation.getAmount(), remaining,
                earlier.stream().map(other -> other.getPayment().getReceiptNumber()).distinct().toList());
    }

    private static ReceiptDetailDTO.Method method(PaymentLine line) {
        PaymentAccount account = line.getAccount();
        return new ReceiptDetailDTO.Method(line.getMethod().getName(),
                account == null ? null : account.getName(),
                account == null ? null : account.getBankName(),
                account == null ? null : account.getAccountNumber(),
                line.getAmount(), line.getReference(), line.getChequeNumber(), line.getChequeDueDate());
    }
}