package com.vince.pos.shared;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class DocumentNumberService {

    private final EntityManager em;

    public DocumentNumberService(EntityManager em) {
        this.em = em;
    }

    /** Next sale code, like 20261121-0001. The number restarts every month. */
    @Transactional
    public String nextSaleCode(LocalDateTime when) {
        String period = when.format(DateTimeFormatter.ofPattern("yyyyMM"));
        int number = next("SALE", period);
        return when.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-" + String.format("%04d", number);
    }

    private int next(String docType, String period) {
        Number result = (Number) em.createNativeQuery("""
                INSERT INTO document_counters (doc_type, period, last_number)
                VALUES (:docType, :period, 1)
                ON CONFLICT (doc_type, period)
                DO UPDATE SET last_number = document_counters.last_number + 1
                RETURNING last_number
                """)
                .setParameter("docType", docType)
                .setParameter("period", period)
                .getSingleResult();
        return result.intValue();
    }

    /** Next receipt number, like RCV-20261209-0001. Counts up within a month, like sale codes. */
    @Transactional
    public String nextReceiptCode(LocalDateTime when) {
        String period = when.format(DateTimeFormatter.ofPattern("yyyyMM"));
        int number = next("RECEIPT", period);
        return "RCV-" + when.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-" + String.format("%04d", number);
    }

    /** Next supplier payment number, like PAY-20261223-0001. Counts up within a month. */
    @Transactional
    public String nextSupplierPaymentCode(LocalDateTime when) {
        String period = when.format(DateTimeFormatter.ofPattern("yyyyMM"));
        int number = next("SUPPLIER_PAYMENT", period);
        return "PAY-" + when.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-" + String.format("%04d", number);
    }
}