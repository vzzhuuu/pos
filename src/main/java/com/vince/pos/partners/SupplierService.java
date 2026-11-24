package com.vince.pos.partners;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public SupplierService(SupplierRepository supplierRepository, AuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    public List<Supplier> getAll() {
        return supplierRepository.findAll();
    }

    public Supplier getById(Long id) {
        return supplierRepository.findById(id).orElseThrow();
    }

    @Transactional
    public Supplier create(SupplierRequestDTO request) {
        validate(request);
        Supplier supplier = new Supplier();
        supplier.setName(request.getName().trim());
        supplier.setPhone(trimmed(request.getPhone()));
        supplier.setAddress(trimmed(request.getAddress()));
        Supplier saved = supplierRepository.save(supplier);

        auditService.record(AuditAction.SUPPLIER_CREATED, "Supplier", saved.getId(), null, saved.getName());
        return saved;
    }

    @Transactional
    public Supplier update(Long id, SupplierRequestDTO request) {
        validate(request);
        Supplier existing = getById(id);

        String name = request.getName().trim();
        String phone = request.getPhone() == null ? existing.getPhone() : request.getPhone().trim();
        String address = request.getAddress() == null ? existing.getAddress() : request.getAddress().trim();

        ChangeList changes = new ChangeList()
                .add("name", existing.getName(), name)
                .add("phone", existing.getPhone(), phone)
                .add("address", existing.getAddress(), address);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setName(name);
        existing.setPhone(phone);
        existing.setAddress(address);
        Supplier saved = supplierRepository.save(existing);

        auditService.record(AuditAction.SUPPLIER_UPDATED, "Supplier", saved.getId(), null,
                saved.getName() + ": " + changes);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        Supplier supplier = getById(id);
        try {
            supplierRepository.delete(supplier);
            supplierRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This supplier has recorded purchases and cannot be deleted");
        }
        auditService.record(AuditAction.SUPPLIER_DELETED, "Supplier", id, null, supplier.getName());
    }

    private void validate(SupplierRequestDTO request) {
        if (request.getName() == null || request.getName().trim().isEmpty())
            throw new ValidationException("Supplier name cannot be empty");
    }

    private String trimmed(String value) {
        return value == null ? null : value.trim();
    }
}