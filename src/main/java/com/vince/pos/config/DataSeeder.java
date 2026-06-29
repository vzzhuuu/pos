package com.vince.pos.config;

import com.vince.pos.model.*;
import com.vince.pos.model.CustomerType;
import com.vince.pos.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class DataSeeder implements CommandLineRunner {

    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    public DataSeeder(CategoryRepository categoryRepository,
                      SupplierRepository supplierRepository,
                      CustomerRepository customerRepository,
                      ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
    }

    @Override
    public void run(String... args) {
        if (categoryRepository.count() > 0) return;

        // Categories
        Category beverages = categoryRepository.save(new Category(null, "Beverages", "BEV"));
        Category snacks = categoryRepository.save(new Category(null, "Snacks", "SNK"));
        Category dairy = categoryRepository.save(new Category(null, "Dairy", "DRY"));
        Category cleaning = categoryRepository.save(new Category(null, "Cleaning", "CLN"));
        Category personalCare = categoryRepository.save(new Category(null, "Personal Care", "PRC"));

        // Suppliers
        supplierRepository.save(new Supplier(null, "Chemist Warehouse", "0312345678", "Melbourne"));
        supplierRepository.save(new Supplier(null, "Terry White", "0387654321", "Sydney"));
        supplierRepository.save(new Supplier(null, "Priceline", "0356789012", "Brisbane"));

        // Customers
        customerRepository.save(new Customer(null, "City Medical Centre", "0412111222", "Melbourne", "", 5.0, CustomerType.WHOLESALE, null));
        customerRepository.save(new Customer(null, "Bayside Clinic", "0413222333", "Sydney", "", 8.0, CustomerType.WHOLESALE, null));
        customerRepository.save(new Customer(null, "Walk-in", null, null, "", 0.0, CustomerType.RETAIL, null));

        // Products
        productRepository.save(new Product(null, beverages, "Coca Cola 1.25L",  "BEV0001", "bottle", 4.0, 4.0, 3.0, 50, 10, true, 0, LocalDateTime.now()));
        productRepository.save(new Product(null, snacks, "Smiths Chips BBQ",  "SNK0002", "bag", 3.0, 3.0, 2.0, 40, 10, true, 0, LocalDateTime.now()));
        productRepository.save(new Product(null, dairy, "Full Cream Milk 2L",  "DRY0003", "carton", 5.0, 5.0, 4.0, 30, 10, true, 0 , LocalDateTime.now()));
        productRepository.save(new Product(null, snacks, "Tim Tams Original", "SNK0004", "pack", 4.0, 4.0, 3.0, 35, 10, true, 0,  LocalDateTime.now()));
        productRepository.save(new Product(null, cleaning, "Dettol Spray", "CLN0005", "bottle", 8.0, 8.0, 6.0, 20, 10, true, 0, LocalDateTime.now()));
        productRepository.save(new Product(null, personalCare, "Head & Shoulders", "PRC0006", "bottle", 10.0, 10.0, 8.0, 25, 10, true, 0, LocalDateTime.now()));
    }
}