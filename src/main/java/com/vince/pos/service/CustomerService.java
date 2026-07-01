package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.Customer;
import com.vince.pos.repository.CustomerRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public List<Customer> getAll() {
        return customerRepository.findAll();
    }

    public Customer getById(Long id) {
        return customerRepository.findById(id).orElseThrow();
    }

    public Customer create(Customer customer) {
        validateCustomer(customer);
        return customerRepository.save(customer);
    }

    public Customer update(Long id, Customer updated) {
        validateCustomer(updated);
        Customer existing = getById(id);
        existing.setName(updated.getName());
        existing.setPhone(updated.getPhone());
        existing.setAddress(updated.getAddress());
        existing.setDiscountPercentage(updated.getDiscountPercentage());
        existing.setPriceTier(updated.getPriceTier());
        existing.setTaxFileNumber(updated.getTaxFileNumber());
        return customerRepository.save(existing);
    }

    public void delete(Long id) {
        customerRepository.deleteById(id);
    }

    private void validateCustomer(Customer customer) {
        if (customer.getDiscountPercentage() < 0)
            throw new ValidationException("Discount cannot be negative");
        if (customer.getDiscountPercentage() > 100)
            throw new ValidationException("Discount percentage cannot exceed 100");
    }
}
