package com.vince.pos.payments.payables;

import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.purchasing.*;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PayableService {

    private final PayableRepository payableRepository;
    private final PurchaseRepository purchaseRepository;
    private final SupplierRepository supplierRepository;

    public PayableService(PayableRepository payableRepository, PurchaseRepository purchaseRepository,
                          SupplierRepository supplierRepository) {
        this.payableRepository = payableRepository;
        this.purchaseRepository = purchaseRepository;
        this.supplierRepository = supplierRepository;
    }

    /**
     * A purchase to be paid later becomes something the shop owes the supplier.
     * One paid at delivery owes nothing, so no row is made. Runs inside the purchase's transaction.
     */
    @EventListener
    public void onPurchasePosted(PurchasePosted event) {
        if (event.paymentTerm() == null || event.paymentTerm() == PaymentTerm.COD || event.supplierId() == null) {
            return;
        }
        BigDecimal total = event.total() == null ? BigDecimal.ZERO : event.total();
        LocalDateTime start = event.date() == null ? LocalDateTime.now() : event.date();

        Payable payable = new Payable();
        payable.setPurchase(purchaseRepository.getReferenceById(event.purchaseId()));
        payable.setSupplier(supplierRepository.getReferenceById(event.supplierId()));
        payable.setAmountOwed(total);
        payable.setAmountPaid(BigDecimal.ZERO);
        payable.setPaymentStatus(total.signum() == 0 ? PaymentStatus.SETTLED : PaymentStatus.PENDING);
        payable.setDueDate(event.paymentTerm().dueFrom(start));
        payableRepository.save(payable);
    }

    @EventListener
    public void onPurchaseReversed(PurchaseReversed event) {
        payableRepository.findByPurchaseId(event.purchaseId()).ifPresent(payable -> {
            if (payable.getAmountPaid().signum() > 0) {
                throw new ValidationException("This purchase can't be reversed: " + payable.getAmountPaid()
                        + " has already been paid to the supplier. Void those payments first.");
            }
        });
    }

    @EventListener
    public void onPurchaseTotalChanged(PurchaseTotalChanged event) {
        payableRepository.findByPurchaseId(event.purchaseId()).ifPresent(payable -> {
            BigDecimal newTotal = event.newTotal();
            if (newTotal.compareTo(payable.getAmountPaid()) < 0) {
                throw new ValidationException("This cost can't be corrected: " + payable.getAmountPaid()
                        + " has already been paid, which is more than the new total of " + newTotal + ".");
            }
            payable.setAmountOwed(newTotal);
            if (newTotal.compareTo(payable.getAmountPaid()) == 0) {
                payable.setPaymentStatus(PaymentStatus.SETTLED);
            } else if (payable.getAmountPaid().signum() == 0) {
                payable.setPaymentStatus(PaymentStatus.PENDING);
            } else {
                payable.setPaymentStatus(PaymentStatus.PARTIAL);
            }
            payableRepository.save(payable);
        });
    }

    @EventListener
    public void onPurchaseSupplierChanged(PurchaseSupplierChanged event) {
        payableRepository.findByPurchaseId(event.purchaseId()).ifPresent(payable -> {
            if (payable.getAmountPaid().signum() > 0) {
                throw new ValidationException("The supplier can't be changed: " + payable.getAmountPaid()
                        + " has already been paid to the current supplier.");
            }
            payable.setSupplier(supplierRepository.getReferenceById(event.newSupplierId()));
            payableRepository.save(payable);
        });
    }

    @Transactional(readOnly = true)
    public List<OpenSupplierDTO> suppliersWeOwe() {
        return payableRepository.openTotalsBySupplier(PaymentStatus.SETTLED, DocumentStatus.POSTED);
    }

    @Transactional(readOnly = true)
    public List<OpenPayableDTO> openPayables(Long supplierId) {
        return payableRepository.findOpenForSupplier(supplierId, PaymentStatus.SETTLED, DocumentStatus.POSTED)
                .stream()
                .map(p -> new OpenPayableDTO(p.getId(), p.getPurchase().getId(),
                        p.getPurchase().getSupplierInvoiceNumber(), p.getPurchase().getDate(), p.getDueDate(),
                        p.getAmountOwed(), p.getAmountPaid(), p.getAmountOwed().subtract(p.getAmountPaid()),
                        String.valueOf(p.getPaymentStatus())))
                .toList();
    }
}