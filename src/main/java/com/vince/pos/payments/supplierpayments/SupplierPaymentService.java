package com.vince.pos.payments.supplierpayments;

import com.vince.pos.identity.CurrentUserService;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierBankAccount;
import com.vince.pos.partners.SupplierBankAccountRepository;
import com.vince.pos.payments.SupplierPaymentMade;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentAccountRepository;
import com.vince.pos.payments.accounts.PaymentMethod;
import com.vince.pos.payments.accounts.PaymentMethodRepository;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.Money;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Builds and saves one payment to a supplier. Spreading it over invoices is done by the caller. */
@Service
public class SupplierPaymentService {

    private static final String DEFAULT_METHOD = "CASH";
    private static final String BANK_TYPE = "BANK";

    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentLineRepository lineRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final PaymentMethodRepository methodRepository;
    private final PaymentAccountRepository accountRepository;
    private final SupplierBankAccountRepository supplierAccounts;
    private final DocumentNumberService documentNumberService;
    private final CurrentUserService currentUserService;
    private final ApplicationEventPublisher events;

    public SupplierPaymentService(SupplierPaymentRepository paymentRepository,
                                  SupplierPaymentLineRepository lineRepository,
                                  SupplierPaymentAllocationRepository allocationRepository,
                                  PaymentMethodRepository methodRepository,
                                  PaymentAccountRepository accountRepository,
                                  SupplierBankAccountRepository supplierAccounts,
                                  DocumentNumberService documentNumberService,
                                  CurrentUserService currentUserService,
                                  ApplicationEventPublisher events) {
        this.paymentRepository = paymentRepository;
        this.lineRepository = lineRepository;
        this.allocationRepository = allocationRepository;
        this.methodRepository = methodRepository;
        this.accountRepository = accountRepository;
        this.supplierAccounts = supplierAccounts;
        this.documentNumberService = documentNumberService;
        this.currentUserService = currentUserService;
        this.events = events;
    }

    /**
     * Saves one payment: its lines (the methods used) and where the money went (the shares),
     * then announces it. The caller has already checked that the lines add up to the shares.
     */
    @Transactional
    public SupplierPayment createPayment(Supplier supplier, List<SupplierPaymentLine> lines,
                                         List<PayableShare> shares, String note, String idempotencyKey) {
        BigDecimal total = BigDecimal.ZERO;
        for (SupplierPaymentLine line : lines) {
            total = total.add(line.getAmount());
        }

        LocalDateTime now = LocalDateTime.now();
        SupplierPayment payment = new SupplierPayment();
        payment.setPaymentNumber(documentNumberService.nextSupplierPaymentCode(now));
        payment.setSupplier(supplier);
        payment.setAmount(total);
        payment.setPaidAt(now);
        payment.setNote(clean(note));
        payment.setIdempotencyKey(idempotencyKey);
        payment.setCreatedBy(currentUserService.require().getUsername());
        payment = paymentRepository.save(payment);

        for (SupplierPaymentLine line : lines) {
            line.setPayment(payment);
            lineRepository.save(line);
        }
        for (PayableShare share : shares) {
            SupplierPaymentAllocation allocation = new SupplierPaymentAllocation();
            allocation.setPayment(payment);
            allocation.setPayable(share.payable());
            allocation.setAmount(share.amount());
            allocationRepository.save(allocation);
        }

        List<SupplierPaymentMade.Line> announced = lines.stream()
                .map(line -> new SupplierPaymentMade.Line(line.getMethod().getCode(),
                        line.getAccount() == null ? null : line.getAccount().getId(), line.getAmount()))
                .toList();
        events.publishEvent(new SupplierPaymentMade(payment.getId(), payment.getPaymentNumber(),
                supplier.getId(), total, now, announced));
        return payment;
    }

    /** One method line, checked against what that method needs. Nothing is saved here. */
    public SupplierPaymentLine buildLine(SupplierPaymentLineRequestDTO request, Supplier supplier) {
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new ValidationException("Each payment method needs an amount above 0");
        }
        String code = isBlank(request.methodCode()) ? DEFAULT_METHOD : request.methodCode().trim();
        PaymentMethod method = methodRepository.findByCode(code)
                .filter(PaymentMethod::isActive)
                .orElseThrow(() -> new ValidationException("Unknown payment method " + code));

        if (!method.getDirection().allowsOut()) {
            throw new ValidationException(method.getName() + " can only be used to receive money, not to pay a supplier");
        }

        PaymentAccount account = null;
        if (method.isNeedsAccount()) {
            if (request.accountId() == null) {
                throw new ValidationException("Pick the shop account the money is paid from");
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

        SupplierPaymentLine line = new SupplierPaymentLine();
        line.setMethod(method);
        line.setAccount(account);
        line.setAmount(Money.round(request.amount()));
        line.setReference(clean(request.reference()));
        line.setChequeNumber(clean(request.chequeNumber()));
        line.setChequeDueDate(request.chequeDueDate());

        if (BANK_TYPE.equals(method.getMethodType())) {
            copySupplierAccount(line, request.supplierAccountId(), supplier);
        }
        return line;
    }

    // The picked supplier account, or the supplier's main one. Its details are copied onto the line
    // so editing the supplier later never changes a payment that was already made.
    private void copySupplierAccount(SupplierPaymentLine line, Long pickedId, Supplier supplier) {
        SupplierBankAccount target;
        if (pickedId != null) {
            target = supplierAccounts.findById(pickedId)
                    .filter(SupplierBankAccount::isActive)
                    .orElseThrow(() -> new ValidationException("That supplier bank account does not exist"));
            if (!target.getSupplier().getId().equals(supplier.getId())) {
                throw new ValidationException("That bank account belongs to a different supplier");
            }
        } else {
            List<SupplierBankAccount> usable =
                    supplierAccounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(supplier.getId());
            if (usable.isEmpty()) {
                throw new ValidationException("This supplier has no bank account yet. Add one on the supplier page first");
            }
            target = usable.get(0);   // the main account comes first
        }
        line.setSupplierAccount(target);
        line.setToBankName(target.getBankName());
        line.setToAccountNumber(target.getAccountNumber());
        line.setToAccountHolder(target.getAccountHolder());
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static String clean(String text) {
        return isBlank(text) ? null : text.trim();
    }
}