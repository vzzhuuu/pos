package com.vince.pos.partners;

import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;

    public SupplierService(SupplierRepository supplierRepository) {
        this.supplierRepository = supplierRepository;
    }

    public List<Supplier> getAll() {
        return supplierRepository.findAll();
    }

    public Supplier getById(Long id) {
        return supplierRepository.findById(id).orElseThrow();
    }

    public Supplier create(Supplier supplier) {
        validateSupplier(supplier);
        return supplierRepository.save(supplier);
    }

    public Supplier update(Long id, Supplier updated) {
        validateSupplier(updated);
        Supplier existing = getById(id);
        existing.setName(updated.getName());
        existing.setPhone(updated.getPhone());
        existing.setAddress(updated.getAddress());
        return supplierRepository.save(existing);
    }

    public void delete(Long id) {
        supplierRepository.deleteById(id);
    }

    private void validateSupplier(Supplier supplier) {
        if (supplier.getName() == null || supplier.getName().trim().isEmpty())
            throw new ValidationException("Supplier name cannot be empty");
    }
}
