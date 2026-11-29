package com.vince.pos.bootstrap;

import com.vince.pos.catalog.Category;
import com.vince.pos.catalog.CategoryRepository;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseItem;
import com.vince.pos.purchasing.PurchaseRequestDTO;
import com.vince.pos.partners.*;
import com.vince.pos.purchasing.PurchaseService;
import com.vince.pos.shared.RandomSecret;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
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

    private static BigDecimal m(String value) {
        return new BigDecimal(value);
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

        customerRepository.save(new Customer(null, "City Medical Centre", "0412111222", "Melbourne", "", m("5"), CustomerType.WHOLESALE, LocalDateTime.now()));
        customerRepository.save(new Customer(null, "Bayside Clinic", "0413222333", "Sydney", "", m("8"), CustomerType.WHOLESALE, LocalDateTime.now()));
        customerRepository.save(new Customer(null, "Walk-in", null, null, "", m("0"), CustomerType.RETAIL, LocalDateTime.now()));

        Product coke = productRepository.save(new Product(null, beverages, "Coca Cola 1.25L", "BEV0001", "bottle", m("4.00"), m("3.00"), 0, 10, true, 5, LocalDateTime.now()));
        Product chips = productRepository.save(new Product(null, snacks, "Smiths Chips BBQ", "SNK0002", "bag", m("3.00"), m("2.00"), 0, 10, true, 5, LocalDateTime.now()));
        Product milk = productRepository.save(new Product(null, dairy, "Full Cream Milk 2L", "DRY0003", "carton", m("5.00"), m("4.00"), 0, 10, true, 3, LocalDateTime.now()));
        Product timtams = productRepository.save(new Product(null, snacks, "Tim Tams Original", "SNK0004", "pack", m("4.00"), m("3.00"), 0, 10, true, 5, LocalDateTime.now()));
        Product dettol = productRepository.save(new Product(null, cleaning, "Dettol Spray", "CLN0005", "bottle", m("8.00"), m("6.00"), 0, 10, true, 4, LocalDateTime.now()));
        Product headshoulders = productRepository.save(new Product(null, personalCare, "Head & Shoulders", "PRC0006", "bottle", m("10.00"), m("8.00"), 0, 10, true, 4, LocalDateTime.now()));
        Product sprite = productRepository.save(new Product(null, beverages, "Sprite 1.25L", "BEV0007", "bottle", m("4.00"), m("3.00"), 0, 10, true, 5, LocalDateTime.now()));
        Product doritos = productRepository.save(new Product(null, snacks, "Doritos Cheese", "SNK0008", "bag", m("3.50"), m("2.50"), 0, 10, true, 5, LocalDateTime.now()));
        Product yogurt = productRepository.save(new Product(null, dairy, "Greek Yogurt 1kg", "DRY0009", "tub", m("6.00"), m("4.50"), 0, 10, true, 3, LocalDateTime.now()));
        Product handwash = productRepository.save(new Product(null, cleaning, "Dettol Hand Wash", "CLN0010", "bottle", m("5.00"), m("3.50"), 0, 10, true, 4, LocalDateTime.now()));

        String adminPassword = RandomSecret.password();
        User admin = new User();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole("ADMIN");
        userRepository.save(admin);
        System.out.println();
        System.out.println("Dev admin created. username: admin   password: " + adminPassword + "   (shown once)");
        System.out.println();

        // Purchase batches for each product to establish stock
        seedPurchase(supplier1, admin, coke, 50, m("3.00"));
        seedPurchase(supplier1, admin, chips, 40, m("2.00"));
        seedPurchase(supplier2, admin, milk, 30, m("4.00"));
        seedPurchase(supplier2, admin, timtams, 35, m("3.00"));
        seedPurchase(supplier3, admin, dettol, 20, m("6.00"));
        seedPurchase(supplier3, admin, headshoulders, 25, m("8.00"));
        seedPurchase(supplier1, admin, sprite, 50, m("3.00"));
        seedPurchase(supplier1, admin, doritos, 40, m("2.50"));
        seedPurchase(supplier2, admin, yogurt, 20, m("4.50"));
        seedPurchase(supplier3, admin, handwash, 30, m("3.50"));
    }

    private void seedPurchase(Supplier supplier, User user, Product product, int quantity, BigDecimal buyPrice) {
        BigDecimal total = buyPrice.multiply(BigDecimal.valueOf(quantity));

        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setUser(user);
        purchase.setTotalAmount(total);
        purchase.setDate(LocalDateTime.now().minusDays(30));

        PurchaseItem item = new PurchaseItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setBuyPrice(buyPrice);
        item.setSubtotal(total);
        item.setExpiryDate(LocalDateTime.now().plusYears(1));

        PurchaseRequestDTO dto = new PurchaseRequestDTO(purchase, List.of(item));
        purchaseService.createWithItems(dto);
    }
}