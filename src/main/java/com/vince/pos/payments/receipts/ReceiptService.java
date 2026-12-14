package com.vince.pos.payments.receipts;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.debts.*;
import com.vince.pos.shared.DocumentStatus;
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

/** Takes one payment from a customer and spreads it over several invoices. */
@Service
public class ReceiptService {

    private static final String ADVANCE = "ADVANCE";

    private final CustomerCreditRepository creditRepository;
    private final DebtRepository debtRepository;
    private final DebtService debtService;
    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentLineRepository lineRepository;

    public ReceiptService(DebtRepository debtRepository, DebtService debtService,
                          PaymentService paymentService, PaymentRepository paymentRepository,
                          PaymentAllocationRepository allocationRepository,
                          PaymentLineRepository lineRepository, CustomerCreditRepository creditRepository) {
        this.debtRepository = debtRepository;
        this.debtService = debtService;
        this.paymentService = paymentService;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.lineRepository = lineRepository;
        this.creditRepository = creditRepository;
    }

    /** Pays one debt with one method: the quick action on the debts page. */
    @Transactional
    public DebtPaymentResult payDebt(Long debtId, DebtPaymentRequestDTO request) {
        BigDecimal amount = request.getAmount();
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("Payment must be greater than 0");
        }
        Debt debt = debtService.getById(debtId);
        BigDecimal payment = Money.round(amount);
        debtService.checkPayable(debt, payment);

        // The receipt comes first, so a bad method or account stops everything before any change
        Payment receipt = paymentService.recordForDebt(debt, payment, request);

        debtService.applyPayment(debt, payment, receipt.getReceiptNumber());
        return new DebtPaymentResult(debt, receipt.getReceiptNumber());
    }

    @Transactional
    public ReceiptResult record(ReceiptRequestDTO request) {
        // The same key twice means the browser repeated itself: hand back the receipt already made
        String key = IdempotencyKeys.clean(request.idempotencyKey());
        if (key != null) {
            Optional<Payment> already = paymentRepository.findByIdempotencyKey(key);
            if (already.isPresent()) {
                return replay(already.get());
            }
        }

        if (request.customerId() == null) {
            throw new ValidationException("Pick a customer");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new ValidationException("Add at least one payment method");
        }
        if (request.invoices() == null || request.invoices().isEmpty()) {
            throw new ValidationException("Pick at least one invoice");
        }

        List<PaymentLine> lines = request.lines().stream().map(paymentService::buildLine).toList();
        BigDecimal total = BigDecimal.ZERO;
        for (PaymentLine line : lines) {
            total = total.add(line.getAmount());
        }

        // The invoices: each must exist, belong to this customer, and be listed once
        Map<Long, Debt> debts = new LinkedHashMap<>();
        Map<Long, BigDecimal> typed = new LinkedHashMap<>();
        for (ReceiptRequestDTO.Invoice invoice : request.invoices()) {
            if (invoice.debtId() == null) {
                throw new ValidationException("An invoice is missing");
            }
            if (debts.containsKey(invoice.debtId())) {
                throw new ValidationException("The same invoice is listed twice");
            }
            Debt debt = debtRepository.findById(invoice.debtId())
                    .orElseThrow(() -> new ValidationException("Invoice not found"));
            if (debt.getCustomer() == null || !request.customerId().equals(debt.getCustomer().getId())) {
                throw new ValidationException("An invoice belongs to a different customer");
            }
            debts.put(debt.getId(), debt);
            if (invoice.amount() != null) {
                BigDecimal amount = Money.round(invoice.amount());
                if (amount.signum() <= 0) {
                    throw new ValidationException("An invoice amount must be above 0");
                }
                debtService.checkPayable(debt, amount);
                typed.put(debt.getId(), amount);
            }
        }

        // What is left after the typed amounts is spread over the others, oldest invoice first
        BigDecimal pool = total;
        for (BigDecimal amount : typed.values()) {
            pool = pool.subtract(amount);
        }

        // Money beyond the invoices is either refused or kept for the customer as an advance
        if (pool.signum() < 0) {
            throw new ValidationException("The invoice amounts add up to more than the " + total + " received");
        }
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>(typed);
        List<Debt> automatic = debts.values().stream()
                .filter(debt -> !typed.containsKey(debt.getId()))
                .sorted(Comparator.comparing((Debt debt) -> debt.getSale().getDate(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Debt::getId))
                .toList();
        for (Debt debt : automatic) {
            if (pool.signum() == 0) {
                break;
            }
            BigDecimal remaining = debt.getAmountOwed().subtract(debt.getAmountPaid());
            BigDecimal take = remaining.min(pool);
            if (take.signum() > 0) {
                debtService.checkPayable(debt, take);
                amounts.put(debt.getId(), take);
                pool = pool.subtract(take);
            }
        }

        // Money beyond the invoices is either refused or kept for the customer as an advance
        BigDecimal advance = BigDecimal.ZERO;
        if (pool.signum() > 0) {
            if (!ADVANCE.equalsIgnoreCase(request.overpayment())) {
                throw new ValidationException("Received " + total + " but the invoices only take "
                        + total.subtract(pool) + ". Pick more invoices or lower the amount");
            }
            advance = pool;
        }

        List<ReceiptAllocation> allocations = amounts.entrySet().stream()
                .map(entry -> new ReceiptAllocation(debts.get(entry.getKey()), entry.getValue()))
                .toList();
        Customer customer = debts.values().iterator().next().getCustomer();
        Payment payment = paymentService.createReceipt(customer, lines, allocations, request.note(), key);
        for (ReceiptAllocation allocation : allocations) {
            debtService.applyPayment(allocation.debt(), allocation.amount(), payment.getReceiptNumber());
        }

        if (advance.signum() > 0) {
            CustomerCredit credit = new CustomerCredit();
            credit.setCustomer(customer);
            credit.setPayment(payment);
            credit.setAmount(advance);
            creditRepository.save(credit);
        }

        return new ReceiptResult(payment.getId(), payment.getReceiptNumber(), total,
                allocations.stream().map(a -> item(a.debt(), a.amount())).toList(), advance);
    }

    @Transactional(readOnly = true)
    public List<OpenCustomerDTO> customersWithOpenInvoices() {
        return debtRepository.openTotalsByCustomer(PaymentStatus.SETTLED, DocumentStatus.POSTED);
    }

    @Transactional(readOnly = true)
    public List<OpenInvoiceDTO> openInvoices(Long customerId) {
        return debtRepository.findOpenForCustomer(customerId, PaymentStatus.SETTLED, DocumentStatus.POSTED).stream()
                .map(debt -> new OpenInvoiceDTO(debt.getId(), debt.getSale().getSaleCode(),
                        debt.getSale().getDate(), debt.getDueDate(), debt.getAmountOwed(), debt.getAmountPaid(),
                        debt.getAmountOwed().subtract(debt.getAmountPaid()), String.valueOf(debt.getPaymentStatus())))
                .toList();
    }

    /** Every receipt that paid part of this debt, oldest first. */
    @Transactional(readOnly = true)
    public List<DebtReceiptDTO> receiptsForDebt(Long debtId) {
        debtService.getById(debtId);   // a clear "not found" for a debt that doesn't exist
        return allocationRepository.findByDebtIdOrderByIdAsc(debtId).stream().map(allocation -> {
            Payment payment = allocation.getPayment();
            List<String> methods = lineRepository.findByPaymentId(payment.getId()).stream()
                    .map(ReceiptService::describe)
                    .toList();
            return new DebtReceiptDTO(payment.getId(), payment.getReceiptNumber(), payment.getPaidAt(),
                    allocation.getAmount(), payment.getAmount(), String.valueOf(payment.getStatus()),
                    payment.getCreatedBy(), payment.getNote(), methods);
        }).toList();
    }

    private static String describe(PaymentLine line) {
        StringBuilder text = new StringBuilder(line.getMethod().getName());
        if (line.getAccount() != null) {
            text.append(" to ").append(line.getAccount().getName());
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

    private ReceiptResult replay(Payment payment) {
        List<ReceiptResult.Item> items = allocationRepository.findByPaymentId(payment.getId()).stream()
                .map(allocation -> item(allocation.getDebt(), allocation.getAmount()))
                .toList();
        BigDecimal advance = creditRepository.findByPaymentId(payment.getId()).stream()
                .map(CustomerCredit::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ReceiptResult(payment.getId(), payment.getReceiptNumber(), payment.getAmount(), items, advance);
    }

    private ReceiptResult.Item item(Debt debt, BigDecimal paid) {
        return new ReceiptResult.Item(debt.getId(), debt.getSale().getSaleCode(), paid,
                debt.getAmountOwed().subtract(debt.getAmountPaid()), String.valueOf(debt.getPaymentStatus()));
    }
}