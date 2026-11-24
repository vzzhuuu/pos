package com.vince.pos.partners;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository, AuditService auditService) {
        this.customerRepository = customerRepository;
        this.auditService = auditService;
    }

    public List<Customer> getAll() {
        return customerRepository.findAll();
    }

    public Customer getById(Long id) {
        return customerRepository.findById(id).orElseThrow();
    }

    @Transactional
    public Customer create(CustomerRequestDTO request) {
        validate(request);
        Customer customer = new Customer();
        customer.setName(request.getName().trim());
        customer.setPhone(trimmed(request.getPhone()));
        customer.setAddress(trimmed(request.getAddress()));
        customer.setDiscountPercentage(request.getDiscountPercentage() == null
                ? BigDecimal.ZERO : request.getDiscountPercentage());
        customer.setPriceTier(request.getPriceTier());
        customer.setTaxFileNumber(trimmed(request.getTaxFileNumber()));
        Customer saved = customerRepository.save(customer);

        auditService.record(AuditAction.CUSTOMER_CREATED, "Customer", saved.getId(), null, saved.getName());
        return saved;
    }

    // Anything the browser did not send stays as it is
    @Transactional
    public Customer update(Long id, CustomerRequestDTO request) {
        validate(request);
        Customer existing = getById(id);

        String name = request.getName().trim();
        String phone = request.getPhone() == null ? existing.getPhone() : request.getPhone().trim();
        String address = request.getAddress() == null ? existing.getAddress() : request.getAddress().trim();
        BigDecimal discount = request.getDiscountPercentage() == null
                ? existing.getDiscountPercentage() : request.getDiscountPercentage();
        CustomerType priceTier = request.getPriceTier() == null ? existing.getPriceTier() : request.getPriceTier();
        String taxFileNumber = request.getTaxFileNumber() == null
                ? existing.getTaxFileNumber() : request.getTaxFileNumber().trim();

        ChangeList changes = new ChangeList()
                .add("name", existing.getName(), name)
                .add("phone", existing.getPhone(), phone)
                .add("address", existing.getAddress(), address)
                .add("discountPercentage", existing.getDiscountPercentage(), discount)
                .add("priceTier", existing.getPriceTier(), priceTier)
                .addHidden("taxFileNumber", existing.getTaxFileNumber(), taxFileNumber);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setName(name);
        existing.setPhone(phone);
        existing.setAddress(address);
        existing.setDiscountPercentage(discount);
        existing.setPriceTier(priceTier);
        existing.setTaxFileNumber(taxFileNumber);
        Customer saved = customerRepository.save(existing);

        auditService.record(AuditAction.CUSTOMER_UPDATED, "Customer", saved.getId(), null,
                saved.getName() + ": " + changes);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        Customer customer = getById(id);
        try {
            customerRepository.delete(customer);
            customerRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This customer has recorded sales and cannot be deleted");
        }
        auditService.record(AuditAction.CUSTOMER_DELETED, "Customer", id, null, customer.getName());
    }

    private void validate(CustomerRequestDTO request) {
        if (request.getName() == null || request.getName().trim().isEmpty())
            throw new ValidationException("Customer name cannot be empty");
        BigDecimal discount = request.getDiscountPercentage();
        if (discount != null && discount.signum() < 0)
            throw new ValidationException("Discount cannot be negative");
        if (discount != null && discount.compareTo(BigDecimal.valueOf(100)) > 0)
            throw new ValidationException("Discount percentage cannot exceed 100");
    }

    private String trimmed(String value) {
        return value == null ? null : value.trim();
    }
}