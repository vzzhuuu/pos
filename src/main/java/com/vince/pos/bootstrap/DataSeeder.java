package com.vince.pos.bootstrap;

import com.vince.pos.catalog.Category;
import com.vince.pos.catalog.CategoryRepository;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.identity.Role;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseItem;
import com.vince.pos.purchasing.PurchaseRequestDTO;
import com.vince.pos.partners.*;
import com.vince.pos.purchasing.PurchaseService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;

@Profile("dev")
@Component
public class DataSeeder implements CommandLineRunner {

    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final PurchaseService purchaseService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(CategoryRepository categoryRepository,
                      SupplierRepository supplierRepository,
                      CustomerRepository customerRepository,
                      ProductRepository productRepository,
                      PurchaseService purchaseService,
                      UserRepository userRepository,
                      PasswordEncoder passwordEncoder) {
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.purchaseService = purchaseService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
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
        Supplier supplier1 = supplierRepository.save(new Supplier(null, "Chemist Warehouse", "0312345678", "Melbourne"));
        Supplier supplier2 = supplierRepository.save(new Supplier(null, "Terry White", "0387654321", "Sydney"));
        Supplier supplier3 = supplierRepository.save(new Supplier(null, "Priceline", "0356789012", "Brisbane"));

        // Customers
        customerRepository.save(new Customer(null, "City Medical Centre", "0412111222", "Melbourne", "", 5.0, CustomerType.WHOLESALE, LocalDateTime.now()));
        customerRepository.save(new Customer(null, "Bayside Clinic", "0413222333", "Sydney", "", 8.0, CustomerType.WHOLESALE, LocalDateTime.now()));
        customerRepository.save(new Customer(null, "Walk-in", null, null, "", 0.0, CustomerType.RETAIL, LocalDateTime.now()));

        // Products (without stock - stock comes from purchases)
        Product coke = productRepository.save(new Product(null, beverages, "Coca Cola 1.25L", "BEV0001", "bottle", 4.0, 3.0, 0, 10, true, 5, LocalDateTime.now()));
        Product chips = productRepository.save(new Product(null, snacks, "Smiths Chips BBQ", "SNK0002", "bag", 3.0, 2.0, 0, 10, true, 5, LocalDateTime.now()));
        Product milk = productRepository.save(new Product(null, dairy, "Full Cream Milk 2L", "DRY0003", "carton", 5.0, 4.0, 0, 10, true, 3, LocalDateTime.now()));
        Product timtams = productRepository.save(new Product(null, snacks, "Tim Tams Original", "SNK0004", "pack", 4.0, 3.0, 0, 10, true, 5, LocalDateTime.now()));
        Product dettol = productRepository.save(new Product(null, cleaning, "Dettol Spray", "CLN0005", "bottle", 8.0, 6.0, 0, 10, true, 4, LocalDateTime.now()));
        Product headshoulders = productRepository.save(new Product(null, personalCare, "Head & Shoulders", "PRC0006", "bottle", 10.0, 8.0, 0, 10, true, 4, LocalDateTime.now()));
        Product sprite = productRepository.save(new Product(null, beverages, "Sprite 1.25L", "BEV0007", "bottle", 4.0, 3.0, 0, 10, true, 5, LocalDateTime.now()));
        Product doritos = productRepository.save(new Product(null, snacks, "Doritos Cheese", "SNK0008", "bag", 3.5, 2.5, 0, 10, true, 5, LocalDateTime.now()));
        Product yogurt = productRepository.save(new Product(null, dairy, "Greek Yogurt 1kg", "DRY0009", "tub", 6.0, 4.5, 0, 10, true, 3, LocalDateTime.now()));
        Product handwash = productRepository.save(new Product(null, cleaning, "Dettol Hand Wash", "CLN0010", "bottle", 5.0, 3.5, 0, 10, true, 4, LocalDateTime.now()));

        User admin = new User();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);
        System.out.println("Created admin user with password hash: " + admin.getPassword());

        // Purchase batches for each product to establish stock
        seedPurchase(supplier1, admin, coke, 50, 3.0);
        seedPurchase(supplier1, admin, chips, 40, 2.0);
        seedPurchase(supplier2, admin, milk, 30, 4.0);
        seedPurchase(supplier2, admin, timtams, 35, 3.0);
        seedPurchase(supplier3, admin, dettol, 20, 6.0);
        seedPurchase(supplier3, admin, headshoulders, 25, 8.0);
        seedPurchase(supplier1, admin, sprite, 50, 3.0);
        seedPurchase(supplier1, admin, doritos, 40, 2.5);
        seedPurchase(supplier2, admin, yogurt, 20, 4.5);
        seedPurchase(supplier3, admin, handwash, 30, 3.5);
    }

    private void seedPurchase(Supplier supplier, User user, Product product, int quantity, double buyPrice) {
        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setUser(user);
        purchase.setTotalAmount(quantity * buyPrice);
        purchase.setDate(LocalDateTime.now().minusDays(30));

        PurchaseItem item = new PurchaseItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setBuyPrice(buyPrice);
        item.setSubtotal(quantity * buyPrice);
        item.setExpiryDate(LocalDateTime.now().plusYears(1));

        PurchaseRequestDTO dto = new PurchaseRequestDTO(purchase, List.of(item));
        purchaseService.createWithItems(dto);
    }
}