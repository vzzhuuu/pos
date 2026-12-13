package com.vince.pos.payments.debts;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.payments.receipts.Payment;
import com.vince.pos.payments.receipts.PaymentService;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.sales.Sale;
import com.vince.pos.sales.SaleRepository;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.ListPaging;
import com.vince.pos.shared.Money;
import com.vince.pos.shared.PageResponse;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class DebtService {

    private final DebtRepository debtRepository;
    private final SaleRepository saleRepository;
    private final AuditService auditService;
    private final PaymentService paymentService;

    public DebtService(DebtRepository debtRepository, SaleRepository saleRepository,
                       AuditService auditService, PaymentService paymentService) {
        this.debtRepository = debtRepository;
        this.saleRepository = saleRepository;
        this.auditService = auditService;
        this.paymentService = paymentService;
    }

    public PageResponse<Debt> search(String month, String text, int page, int size) {
        ListPaging.MonthRange range = ListPaging.month(month);
        return PageResponse.of(debtRepository.search(range.unbounded(), range.from(), range.to(),
                ListPaging.text(text), ListPaging.page(page, size)));
    }

    public Debt getById(Long id) {
        return debtRepository.findById(id).orElseThrow();
    }

    /** Records money received against a debt. The last payment settles the debt and its sale. */
    @Transactional
    public DebtPaymentResult recordPayment(Long debtId, DebtPaymentRequestDTO request) {
        BigDecimal amount = request.getAmount();
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("Payment must be greater than 0");
        }
        Debt debt = getById(debtId);
        BigDecimal payment = Money.round(amount);
        checkPayable(debt, payment);

        // The receipt comes first, so a bad method or account stops everything before any change
        Payment receipt = paymentService.recordForDebt(debt, payment, request);

        applyPayment(debt, payment, receipt.getReceiptNumber());
        return new DebtPaymentResult(debt, receipt.getReceiptNumber());
    }

    /** Refuses a payment that can't be applied: a reversed sale, or more than is still owed. */
    public void checkPayable(Debt debt, BigDecimal payment) {
        Sale sale = debt.getSale();
        if (sale.getStatus() != DocumentStatus.POSTED) {
            throw new ValidationException("This sale was reversed, so nothing can be paid on it");
        }
        BigDecimal remaining = debt.getAmountOwed().subtract(debt.getAmountPaid());
        if (payment.compareTo(remaining) > 0) {
            throw new ValidationException("Payment is more than the remaining balance on sale " + sale.getSaleCode());
        }
    }

    /** Adds a payment to a debt and its sale. The last payment settles both. */
    @Transactional
    public void applyPayment(Debt debt, BigDecimal payment, String receiptNumber) {
        Sale sale = debt.getSale();
        debt.setAmountPaid(debt.getAmountPaid().add(payment));
        BigDecimal stillOwed = debt.getAmountOwed().subtract(debt.getAmountPaid());
        if (stillOwed.signum() == 0) {
            debt.setPaymentStatus(PaymentStatus.SETTLED);
            sale.setPaymentStatus(PaymentStatus.SETTLED);
        } else {
            debt.setPaymentStatus(PaymentStatus.PARTIAL);   // some paid, some still owed
            sale.setPaymentStatus(PaymentStatus.PARTIAL);
        }
        saleRepository.save(sale);
        debtRepository.save(debt);

        auditService.record(AuditAction.DEBT_PAYMENT, "Debt", debt.getId(), null,
                "Received " + payment + " on sale " + sale.getSaleCode()
                        + " (receipt " + receiptNumber + "), still owed " + stillOwed);
    }

    /** Takes a payment back off a debt and its sale, for a receipt that was voided. */
    @Transactional
    public void undoPayment(Debt debt, BigDecimal payment, String receiptNumber) {
        Sale sale = debt.getSale();
        BigDecimal paid = debt.getAmountPaid().subtract(payment);
        if (paid.signum() < 0) {
            throw new ValidationException("Sale " + sale.getSaleCode() + " has less paid on it than this receipt took");
        }
        debt.setAmountPaid(paid);
        PaymentStatus status = paid.signum() == 0 ? PaymentStatus.PENDING : PaymentStatus.PARTIAL;
        debt.setPaymentStatus(status);
        sale.setPaymentStatus(status);
        saleRepository.save(sale);
        debtRepository.save(debt);

        auditService.record(AuditAction.PAYMENT_VOIDED, "Debt", debt.getId(), null,
                "Receipt " + receiptNumber + " voided: sale " + sale.getSaleCode()
                        + " owes " + debt.getAmountOwed().subtract(paid) + " again");
    }
}