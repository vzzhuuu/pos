package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.payables.Payable;
import com.vince.pos.payments.payables.PayableRepository;
import com.vince.pos.payments.payables.PayableService;
import com.vince.pos.shared.IdempotencyKeys;
import com.vince.pos.shared.Money;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Takes one payment to a supplier and spreads it over several invoices. */
@Service
public class SupplierPaymentRecordService {

    private final PayableRepository payableRepository;
    private final PayableService payableService;
    private final SupplierPaymentService paymentService;
    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;

    public SupplierPaymentRecordService(PayableRepository payableRepository, PayableService payableService,
                                        SupplierPaymentService paymentService,
                                        SupplierPaymentRepository paymentRepository,
                                        SupplierPaymentAllocationRepository allocationRepository) {
        this.payableRepository = payableRepository;
        this.payableService = payableService;
        this.paymentService = paymentService;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
    }

    @Transactional
    public SupplierPaymentResult record(SupplierPaymentRequestDTO request) {
        // The same key twice means the browser repeated itself: hand back the payment already made
        String key = IdempotencyKeys.clean(request.idempotencyKey());
        if (key != null) {
            Optional<SupplierPayment> already = paymentRepository.findByIdempotencyKey(key);
            if (already.isPresent()) {
                return replay(already.get());
            }
        }

        if (request.supplierId() == null) {
            throw new ValidationException("Pick a supplier");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new ValidationException("Add at least one payment method");
        }
        if (request.invoices() == null || request.invoices().isEmpty()) {
            throw new ValidationException("Pick at least one invoice");
        }

        // The invoices: each must exist, belong to this supplier, and be listed once
        Map<Long, Payable> payables = new LinkedHashMap<>();
        Map<Long, BigDecimal> typed = new LinkedHashMap<>();
        for (SupplierPaymentRequestDTO.Invoice invoice : request.invoices()) {
            if (invoice.payableId() == null) {
                throw new ValidationException("An invoice is missing");
            }
            if (payables.containsKey(invoice.payableId())) {
                throw new ValidationException("The same invoice is listed twice");
            }
            Payable payable = payableRepository.findById(invoice.payableId())
                    .orElseThrow(() -> new ValidationException("Invoice not found"));
            if (payable.getSupplier() == null || !request.supplierId().equals(payable.getSupplier().getId())) {
                throw new ValidationException("An invoice belongs to a different supplier");
            }
            payables.put(payable.getId(), payable);
            if (invoice.amount() != null) {
                BigDecimal amount = Money.round(invoice.amount());
                if (amount.signum() <= 0) {
                    throw new ValidationException("An invoice amount must be above 0");
                }
                payableService.checkPayable(payable, amount);
                typed.put(payable.getId(), amount);
            }
        }
        Supplier supplier = payables.values().iterator().next().getSupplier();

        List<SupplierPaymentLine> lines = request.lines().stream()
                .map(line -> paymentService.buildLine(line, supplier)).toList();
        BigDecimal total = BigDecimal.ZERO;
        for (SupplierPaymentLine line : lines) {
            total = total.add(line.getAmount());
        }

        // What is left after the typed amounts is spread over the others, oldest invoice first
        BigDecimal pool = total;
        for (BigDecimal amount : typed.values()) {
            pool = pool.subtract(amount);
        }
        if (pool.signum() < 0) {
            throw new ValidationException("The invoice amounts add up to more than the " + total + " paid");
        }
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>(typed);
        List<Payable> automatic = payables.values().stream()
                .filter(payable -> !typed.containsKey(payable.getId()))
                .sorted(Comparator.comparing((Payable payable) -> payable.getPurchase().getDate(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Payable::getId))
                .toList();
        for (Payable payable : automatic) {
            if (pool.signum() == 0) {
                break;
            }
            BigDecimal remaining = payable.getAmountOwed().subtract(payable.getAmountPaid());
            BigDecimal take = remaining.min(pool);
            if (take.signum() > 0) {
                payableService.checkPayable(payable, take);
                amounts.put(payable.getId(), take);
                pool = pool.subtract(take);
            }
        }

        // Money beyond the invoices is refused (a supplier advance is not built)
        if (pool.signum() > 0) {
            throw new ValidationException("Paid " + total + " but the invoices only take "
                    + total.subtract(pool) + ". Pick more invoices or lower the amount");
        }

        List<PayableShare> shares = amounts.entrySet().stream()
                .map(entry -> new PayableShare(payables.get(entry.getKey()), entry.getValue()))
                .toList();
        SupplierPayment payment = paymentService.createPayment(supplier, lines, shares, request.note(), key);
        for (PayableShare share : shares) {
            payableService.applyPayment(share.payable(), share.amount(), payment.getPaymentNumber());
        }

        return new SupplierPaymentResult(payment.getId(), payment.getPaymentNumber(), total,
                shares.stream().map(share -> item(share.payable(), share.amount())).toList());
    }

    private SupplierPaymentResult replay(SupplierPayment payment) {
        List<SupplierPaymentResult.Item> items = allocationRepository.findByPaymentId(payment.getId()).stream()
                .map(allocation -> item(allocation.getPayable(), allocation.getAmount())).toList();
        return new SupplierPaymentResult(payment.getId(), payment.getPaymentNumber(), payment.getAmount(), items);
    }

    private static SupplierPaymentResult.Item item(Payable payable, BigDecimal paid) {
        String invoice = payable.getPurchase().getSupplierInvoiceNumber();
        if (invoice == null || invoice.isBlank()) {
            invoice = "#" + payable.getPurchase().getId();
        }
        return new SupplierPaymentResult.Item(payable.getId(), invoice, paid,
                payable.getAmountOwed().subtract(payable.getAmountPaid()), String.valueOf(payable.getPaymentStatus()));
    }
}