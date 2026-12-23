package com.vince.pos.payments.receipts;

import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentReceived;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentAccountRepository;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.accounts.PaymentMethodRepository;
import com.vince.pos.payments.debts.Debt;
import com.vince.pos.payments.debts.DebtPaymentRequestDTO;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.Money;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PaymentService {

    private static final String DEFAULT_METHOD = "CASH";

    private final PaymentRepository paymentRepository;
    private final PaymentLineRepository lineRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentMethodRepository methodRepository;
    private final PaymentAccountRepository accountRepository;
    private final DocumentNumberService documentNumberService;
    private final CurrentUserService currentUserService;
    private final ApplicationEventPublisher events;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentLineRepository lineRepository,
                          PaymentAllocationRepository allocationRepository,
                          PaymentMethodRepository methodRepository,
                          PaymentAccountRepository accountRepository,
                          DocumentNumberService documentNumberService,
                          CurrentUserService currentUserService,
                          ApplicationEventPublisher events) {
        this.paymentRepository = paymentRepository;
        this.lineRepository = lineRepository;
        this.allocationRepository = allocationRepository;
        this.methodRepository = methodRepository;
        this.accountRepository = accountRepository;
        this.documentNumberService = documentNumberService;
        this.currentUserService = currentUserService;
        this.events = events;
    }

    /** Saves a receipt for money received against one debt, and announces it. */
    @Transactional
    public Payment recordForDebt(Debt debt, BigDecimal amount, DebtPaymentRequestDTO details) {
        PaymentLine line = buildLine(new PaymentLineRequestDTO(details.getMethodCode(), details.getAccountId(),
                amount, details.getReference(), details.getChequeNumber(), details.getChequeDueDate()));
        return createReceipt(debt.getCustomer(), List.of(line),
                List.of(new ReceiptAllocation(debt, amount)), details.getNote(), null);
    }

    /**
     * Saves one receipt: its lines (the methods used) and where the money went (the allocations),
     * then announces it. The caller has already checked that the lines add up to the allocations.
     */
    @Transactional
    public Payment createReceipt(Customer customer, List<PaymentLine> lines,
                                 List<ReceiptAllocation> allocations, String note, String idempotencyKey) {
        BigDecimal total = BigDecimal.ZERO;
        for (PaymentLine line : lines) {
            total = total.add(line.getAmount());
        }

        LocalDateTime now = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setReceiptNumber(documentNumberService.nextReceiptCode(now));
        payment.setCustomer(customer);
        payment.setAmount(total);
        payment.setPaidAt(now);
        payment.setNote(clean(note));
        payment.setIdempotencyKey(idempotencyKey);
        payment.setCreatedBy(currentUserService.require().getUsername());
        payment = paymentRepository.save(payment);

        for (PaymentLine line : lines) {
            line.setPayment(payment);
            lineRepository.save(line);
        }
        for (ReceiptAllocation part : allocations) {
            PaymentAllocation allocation = new PaymentAllocation();
            allocation.setPayment(payment);
            allocation.setDebt(part.debt());
            allocation.setAmount(part.amount());
            allocationRepository.save(allocation);
        }

        List<PaymentReceived.Line> announced = lines.stream()
                .map(line -> new PaymentReceived.Line(line.getMethod().getCode(),
                        line.getAccount() == null ? null : line.getAccount().getId(), line.getAmount()))
                .toList();
        events.publishEvent(new PaymentReceived(payment.getId(), payment.getReceiptNumber(),
                customer == null ? null : customer.getId(), total, now, announced));
        return payment;
    }

    /** One method line, checked against what that method needs. Nothing is saved here. */
    public PaymentLine buildLine(PaymentLineRequestDTO request) {
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new ValidationException("Each payment method needs an amount above 0");
        }
        String code = isBlank(request.methodCode()) ? DEFAULT_METHOD : request.methodCode().trim();
        PaymentMethod method = methodRepository.findByCode(code)
                .filter(PaymentMethod::isActive)
                .orElseThrow(() -> new ValidationException("Unknown payment method " + code));

        if (!method.getDirection().allowsIn()) {
            throw new ValidationException(method.getName() + " can only be used to pay out, not to receive money");
        }

        PaymentAccount account = null;
        if (method.isNeedsAccount()) {
            if (request.accountId() == null) {
                throw new ValidationException("Pick the shop account that received the money");
            }
            account = accountRepository.findById(request.accountId())
                    .filter(PaymentAccount::isActive)
                    .orElseThrow(() -> new ValidationException("That shop account does not exist"));
        }
        if (method.isNeedsReference() && isBlank(request.reference())) {
            throw new ValidationException("A reference is required for " + method.getName());
        }
        if (method.isNeedsChequeInfo()
                && (isBlank(request.chequeNumber()) || request.chequeDueDate() == null)) {
            throw new ValidationException("Cheque or giro number and due date are required");
        }

        PaymentLine line = new PaymentLine();
        line.setMethod(method);
        line.setAccount(account);
        line.setAmount(Money.round(request.amount()));
        line.setReference(clean(request.reference()));
        line.setChequeNumber(clean(request.chequeNumber()));
        line.setChequeDueDate(request.chequeDueDate());
        return line;
    }

    /**
     * Moves up to maxAmount of receipts from one debt to another, oldest receipt first.
     * A receipt that only partly fits is split: the rest stays on the old debt.
     * Returns how much was moved (less than maxAmount if the old debt has fewer receipts).
     */
    @Transactional
    public BigDecimal moveAllocations(Debt from, Debt to, BigDecimal maxAmount) {
        BigDecimal left = maxAmount;
        for (PaymentAllocation allocation : allocationRepository.findByDebtIdOrderByIdAsc(from.getId())) {
            if (left.signum() <= 0) {
                break;
            }
            BigDecimal move = allocation.getAmount().min(left);
            if (move.compareTo(allocation.getAmount()) == 0) {
                allocation.setDebt(to);
                allocationRepository.save(allocation);
            } else {
                allocation.setAmount(allocation.getAmount().subtract(move));
                allocationRepository.save(allocation);

                PaymentAllocation moved = new PaymentAllocation();
                moved.setPayment(allocation.getPayment());
                moved.setDebt(to);
                moved.setAmount(move);
                allocationRepository.save(moved);
            }
            left = left.subtract(move);
        }
        return maxAmount.subtract(left);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static String clean(String text) {
        return isBlank(text) ? null : text.trim();
    }
}