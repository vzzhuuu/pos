package com.vince.pos.payments;

import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.shared.DocumentNumberService;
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
        PaymentLine line = buildLine(amount, details);   // checks the method before anything is saved

        LocalDateTime now = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setReceiptNumber(documentNumberService.nextReceiptCode(now));
        payment.setCustomer(debt.getCustomer());
        payment.setAmount(amount);
        payment.setPaidAt(now);
        payment.setNote(clean(details.getNote()));
        payment.setCreatedBy(currentUserService.require().getUsername());
        payment = paymentRepository.save(payment);

        line.setPayment(payment);
        lineRepository.save(line);

        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPayment(payment);
        allocation.setDebt(debt);
        allocation.setAmount(amount);
        allocationRepository.save(allocation);

        events.publishEvent(new PaymentReceived(payment.getId(), payment.getReceiptNumber(),
                debt.getCustomer() == null ? null : debt.getCustomer().getId(),
                amount, now,
                List.of(new PaymentReceived.Line(line.getMethod().getCode(),
                        line.getAccount() == null ? null : line.getAccount().getId(), amount))));
        return payment;
    }

    /** One method line, checked against what that method needs. */
    private PaymentLine buildLine(BigDecimal amount, DebtPaymentRequestDTO details) {
        String code = isBlank(details.getMethodCode()) ? DEFAULT_METHOD : details.getMethodCode().trim();
        PaymentMethod method = methodRepository.findByCode(code)
                .filter(PaymentMethod::isActive)
                .orElseThrow(() -> new ValidationException("Unknown payment method " + code));

        PaymentAccount account = null;
        if (method.isNeedsAccount()) {
            if (details.getAccountId() == null) {
                throw new ValidationException("Pick the shop account that received the money");
            }
            account = accountRepository.findById(details.getAccountId())
                    .filter(PaymentAccount::isActive)
                    .orElseThrow(() -> new ValidationException("That shop account does not exist"));
        }
        if (method.isNeedsReference() && isBlank(details.getReference())) {
            throw new ValidationException("A reference is required for " + method.getName());
        }
        if (method.isNeedsChequeInfo()
                && (isBlank(details.getChequeNumber()) || details.getChequeDueDate() == null)) {
            throw new ValidationException("Cheque or giro number and due date are required");
        }

        PaymentLine line = new PaymentLine();
        line.setMethod(method);
        line.setAccount(account);
        line.setAmount(amount);
        line.setReference(clean(details.getReference()));
        line.setChequeNumber(clean(details.getChequeNumber()));
        line.setChequeDueDate(details.getChequeDueDate());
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