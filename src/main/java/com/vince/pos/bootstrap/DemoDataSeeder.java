package com.vince.pos.bootstrap;

import com.vince.pos.catalog.Category;
import com.vince.pos.catalog.CategoryRepository;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.catalog.ProductUnitRepository;
import com.vince.pos.identity.Permission;
import com.vince.pos.identity.Role;
import com.vince.pos.identity.RoleRepository;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.partners.Customer;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.partners.CustomerType;
import com.vince.pos.partners.Supplier;
import com.vince.pos.partners.SupplierRepository;
import com.vince.pos.purchasing.Purchase;
import com.vince.pos.purchasing.PurchaseItem;
import com.vince.pos.purchasing.PurchaseRequestDTO;
import com.vince.pos.purchasing.PurchaseService;
import com.vince.pos.sales.EditSaleRequestDTO;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.sales.ReturnRequestDTO;
import com.vince.pos.sales.Sale;
import com.vince.pos.sales.SaleItem;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.sales.SaleRepository;
import com.vince.pos.sales.SaleRequestDTO;
import com.vince.pos.sales.SaleService;
import com.vince.pos.shared.DocumentNumberService;
import com.vince.pos.shared.RandomSecret;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Fills an EMPTY database with realistic demo data for screenshots and demos.
 * Run it against its own database, never a real one:
 *   --spring.profiles.active=local,demo --spring.datasource.url=jdbc:postgresql://localhost:5432/pos_demo
 *
 * Everything goes through the real services (purchases, sales, reversals, corrections), so stock,
 * the ledger, debts and profit are consistent. Account passwords are random and printed once.
 */
@Profile("demo")
@Component
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final PurchaseService purchaseService;
    private final SaleService saleService;
    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final DocumentNumberService documentNumberService;

    // Optional. The installer's sample-data mode sets these in the config file.
    // Blank (a normal dev run) means random passwords, printed once.
    @Value("${pos.demo.admin-password:}") private String configuredAdminPassword;
    @Value("${pos.demo.manager-password:}") private String configuredManagerPassword;
    @Value("${pos.demo.cashier-password:}") private String configuredCashierPassword;
    @Value("${pos.demo.manager-pin:}") private String configuredManagerPin;

    public DemoDataSeeder(UserRepository userRepository, RoleRepository roleRepository,
                          PasswordEncoder passwordEncoder, CategoryRepository categoryRepository,
                          SupplierRepository supplierRepository, CustomerRepository customerRepository,
                          ProductRepository productRepository, ProductUnitRepository productUnitRepository,
                          PurchaseService purchaseService, SaleService saleService,
                          SaleRepository saleRepository, SaleItemRepository saleItemRepository,
                          DocumentNumberService documentNumberService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.purchaseService = purchaseService;
        this.saleService = saleService;
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.documentNumberService = documentNumberService;
    }

    // name, category, unit, retail, wholesale, buy price, quantity bought, low-stock level,
    // days until expiry, which purchase it arrives in (0, 1 or 2)
    private record Spec(String name, String category, String unit, long retail, long wholesale, long buy,
                        int qty, int low, int expiryDays, int purchaseGroup) {
    }

    private static final List<Spec> SPECS = List.of(
            new Spec("Panadol 500mg 24 Tablets", "Pain Relief", "pack", 28000, 24000, 19500, 240, 30, 540, 0),
            new Spec("Nurofen 200mg 24 Tablets", "Pain Relief", "pack", 46000, 40000, 33000, 180, 25, 480, 0),
            new Spec("Voltaren Emulgel 50g", "Pain Relief", "tube", 89000, 79000, 62000, 60, 15, 420, 1),
            new Spec("Strepsils Honey & Lemon 24", "Cold & Flu", "pack", 38000, 33000, 26000, 150, 20, 300, 0),
            new Spec("Codral Cold & Flu 24 Tablets", "Cold & Flu", "pack", 62000, 55000, 43000, 90, 20, 380, 1),
            new Spec("Claratyne Allergy 10 Tablets", "Cold & Flu", "pack", 52000, 45000, 37000, 70, 15, 45, 1),
            new Spec("Berocca Performance 15 Tablets", "Vitamins", "box", 99000, 88000, 70000, 80, 15, 600, 2),
            new Spec("Cenovis Vitamin C 500mg 60", "Vitamins", "bottle", 72000, 64000, 50000, 8, 12, 30, 1),
            new Spec("Swisse Ultiboost Magnesium 60", "Vitamins", "bottle", 125000, 112000, 90000, 40, 10, 700, 2),
            new Spec("Band-Aid Plastic Strips 50", "First Aid", "box", 35000, 30000, 22000, 200, 30, 900, 0),
            new Spec("Betadine Antiseptic 100ml", "First Aid", "bottle", 42000, 37000, 28000, 100, 20, 700, 1),
            new Spec("Dettol Antiseptic Liquid 250ml", "First Aid", "bottle", 36000, 32000, 24000, 120, 20, 800, 0),
            new Spec("Surgical Face Masks 50", "First Aid", "box", 40000, 35000, 25000, 300, 40, 900, 2),
            new Spec("Sudocrem Antiseptic Cream 60g", "Skin Care", "tub", 68000, 60000, 46000, 45, 12, 500, 2),
            new Spec("Sorbolene Cream 500g", "Skin Care", "tub", 30000, 26000, 18000, 110, 20, 600, 2),
            new Spec("Gaviscon Heartburn Liquid 150ml", "Digestive", "bottle", 65000, 57000, 46000, 6, 15, 365, 1),
            new Spec("Digital Thermometer", "Devices", "unit", 85000, 75000, 55000, 35, 8, 1500, 2)
    );

    private static BigDecimal money(long value) {
        return BigDecimal.valueOf(value);
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("Demo seeder: the database already has users, so nothing was added.");
            return;
        }

        // ---- accounts (random passwords, printed once) ----
        String adminPassword = pick(configuredAdminPassword, RandomSecret.password());
        String managerPassword = pick(configuredManagerPassword, RandomSecret.password());
        String cashierPassword = pick(configuredCashierPassword, RandomSecret.password());
        String managerPin = pick(configuredManagerPin, RandomSecret.pin());

        Role manager = new Role();
        manager.setName("MANAGER");
        manager.setDescription("Runs the shop day to day; can approve overrides with a PIN");
        manager.setPermissions(EnumSet.of(
                Permission.SALE_RETURN, Permission.SALE_EDIT, Permission.SALE_REVERSE,
                Permission.DEBT_PAYMENT, Permission.VIEW_REPORTS, Permission.MANAGE_CUSTOMERS,
                Permission.OVERRIDE_NEGATIVE_STOCK, Permission.PRICE_OVERRIDE));
        roleRepository.save(manager);

        User admin = newUser("admin", adminPassword, Role.ADMIN, null);
        newUser("jordan", managerPassword, "MANAGER", managerPin);
        newUser("sam", cashierPassword, "CASHIER", null);

        actAs(admin);
        try {
            seedCatalogAndPartners();
            seedSales();
        } catch (Exception e) {
            log.error("Demo seeder stopped part-way: {}", e.getMessage(), e);
        } finally {
            SecurityContextHolder.clearContext();
        }

        if (configuredAdminPassword != null && !configuredAdminPassword.isBlank()) {
            // The logs folder is readable by every Windows user, so chosen passwords are never printed
            System.out.println("Demo accounts created: admin, jordan, sam (passwords set by the installer).");
        } else {
            System.out.println();
            System.out.println("=============== DEMO ACCOUNTS (shown once, not stored anywhere) ===============");
            System.out.println("  admin   password: " + adminPassword);
            System.out.println("  jordan  password: " + managerPassword + "   (manager, approval PIN: " + managerPin + ")");
            System.out.println("  sam     password: " + cashierPassword + "   (cashier)");
            System.out.println("===============================================================================");
            System.out.println();
        }
        log.info("Demo seeder: finished.");
    }

    private User newUser(String username, String password, String role, String pin) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(role);
        if (pin != null) {
            user.setPinHash(passwordEncoder.encode(pin));
        }
        return userRepository.save(user);
    }

    private static String pick(String configured, String random) {
        return configured == null || configured.isBlank() ? random : configured.trim();
    }

    // The services read the logged-in user and their permissions from the security context,
    // so the seeder acts as the admin while it works.
    private void actAs(User user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
        for (Permission permission : Permission.values()) {
            authorities.add(new SimpleGrantedAuthority(permission.name()));
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getUsername(), null, authorities));
    }

    // ---------- products, partners, purchases ----------

    private final Map<String, Product> productsByName = new HashMap<>();
    private final Map<Long, Integer> stockLeft = new HashMap<>();        // base units still to sell
    private final Map<Long, List<ProductUnit>> unitsByProduct = new HashMap<>();
    private final List<Customer> customers = new ArrayList<>();
    private Product rapidTestKit;
    private Purchase betadinePurchase;
    private Long betadineItemId;

    private void seedCatalogAndPartners() {
        Map<String, Category> categories = new HashMap<>();
        String[][] categoryList = {
                {"Pain Relief", "PAI"}, {"Cold & Flu", "CLD"}, {"Vitamins", "VIT"}, {"First Aid", "AID"},
                {"Skin Care", "SKN"}, {"Digestive", "DGS"}, {"Devices", "DEV"}};
        for (String[] c : categoryList) {
            categories.put(c[0], categoryRepository.save(new Category(null, c[0], c[1])));
        }

        Supplier southern = supplierRepository.save(new Supplier(null, "Southern Cross Pharma Wholesale", "0390001111", "Melbourne VIC"));
        Supplier bluegum = supplierRepository.save(new Supplier(null, "Bluegum Health Distributors", "0290002222", "Sydney NSW"));
        Supplier harbourview = supplierRepository.save(new Supplier(null, "Harbourview Medical Supplies", "0790003333", "Brisbane QLD"));
        List<Supplier> suppliers = List.of(southern, bluegum, harbourview);

        customers.add(customerRepository.save(new Customer(null, "Walk-in", null, null, "", money(0), CustomerType.RETAIL, LocalDateTime.now())));
        customers.add(customerRepository.save(new Customer(null, "Harbour Street Pharmacy", "0412111222", "12 Harbour St, Melbourne", "", money(5), CustomerType.WHOLESALE, LocalDateTime.now())));
        customers.add(customerRepository.save(new Customer(null, "Greenwood Medical Clinic", "0413222333", "48 Greenwood Ave, Sydney", "", money(8), CustomerType.WHOLESALE, LocalDateTime.now())));
        customers.add(customerRepository.save(new Customer(null, "Northside Aged Care", "0414333444", "3 Park Rd, Brisbane", "", money(6), CustomerType.WHOLESALE, LocalDateTime.now())));
        customers.add(customerRepository.save(new Customer(null, "Emma Collins", "0415444555", "21 Wattle St, Melbourne", "", money(0), CustomerType.RETAIL, LocalDateTime.now())));

        int number = 1;
        Map<Integer, List<PurchaseItem>> groupItems = new HashMap<>();
        for (Spec spec : SPECS) {
            Category category = categories.get(spec.category());
            String prefix = category.getPrefix();
            Product product = productRepository.save(new Product(null, category, spec.name(),
                    prefix + String.format("%04d", number++), spec.unit(),
                    money(spec.retail()), money(spec.wholesale()), 0, spec.low(), true, 5, LocalDateTime.now()));
            productsByName.put(spec.name(), product);
            stockLeft.put(product.getId(), spec.qty());

            PurchaseItem item = new PurchaseItem();
            item.setProduct(product);
            item.setQuantity(spec.qty());
            item.setBasePrice(money(spec.buy()));
            item.setBuyPrice(money(spec.buy()));
            item.setSubtotal(money(spec.buy()).multiply(BigDecimal.valueOf(spec.qty())));
            item.setExpiryDate(LocalDateTime.now().plusDays(spec.expiryDays()));
            groupItems.computeIfAbsent(spec.purchaseGroup(), k -> new ArrayList<>()).add(item);
        }

        // A product that has been sold but whose purchase hasn't been entered yet (cost pending)
        rapidTestKit = productRepository.save(new Product(null, categories.get("Devices"), "Rapid Antigen Test Kit (1 test)",
                "DEV" + String.format("%04d", number), "test", money(45000), money(40000), 0, 20, true, 5, LocalDateTime.now()));

        // Carton units for a few products (priced automatically from the base price)
        addCarton("Panadol 500mg 24 Tablets", "carton", 12);
        addCarton("Nurofen 200mg 24 Tablets", "carton", 12);
        addCarton("Band-Aid Plastic Strips 50", "carton", 10);
        addCarton("Surgical Face Masks 50", "carton", 20);
        addCarton("Dettol Antiseptic Liquid 250ml", "carton", 12);

        // Three purchases, 45 / 28 / 14 days ago
        int[] daysAgo = {45, 28, 14};
        for (int group = 0; group < 3; group++) {
            List<PurchaseItem> items = groupItems.get(group);
            BigDecimal total = items.stream().map(PurchaseItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            Purchase header = new Purchase();
            header.setSupplier(suppliers.get(group));
            header.setTotalAmount(total);
            header.setDate(LocalDateTime.now().minusDays(daysAgo[group]));
            Purchase saved = purchaseService.createWithItems(new PurchaseRequestDTO(header, items));
            if (group == 1) {
                betadinePurchase = saved;
                for (PurchaseItem item : items) {
                    if (item.getProduct().getName().startsWith("Betadine")) betadineItemId = item.getId();
                }
            }
        }

        // A purchase typed in twice by mistake, then reversed (it stays in the history as reversed)
        try {
            Product sorbolene = productsByName.get("Sorbolene Cream 500g");
            PurchaseItem dup = new PurchaseItem();
            dup.setProduct(sorbolene);
            dup.setQuantity(40);
            dup.setBasePrice(money(18000));
            dup.setBuyPrice(money(18000));
            dup.setSubtotal(money(18000).multiply(BigDecimal.valueOf(40)));
            dup.setExpiryDate(LocalDateTime.now().plusDays(600));
            Purchase dupHeader = new Purchase();
            dupHeader.setSupplier(harbourview);
            dupHeader.setTotalAmount(dup.getSubtotal());
            dupHeader.setDate(LocalDateTime.now().minusDays(5));
            Purchase dupSaved = purchaseService.createWithItems(new PurchaseRequestDTO(dupHeader, List.of(dup)));
            purchaseService.reversePurchase(dupSaved.getId(), "Entered twice by mistake");
        } catch (Exception e) {
            log.warn("Demo seeder: could not create the reversed purchase: {}", e.getMessage());
        }
    }

    private void addCarton(String productName, String unitName, int factor) {
        Product product = productsByName.get(productName);
        ProductUnit unit = productUnitRepository.save(new ProductUnit(null, product, unitName, factor, null));
        unitsByProduct.computeIfAbsent(product.getId(), k -> new ArrayList<>()).add(unit);
    }

    // ---------- sales ----------

    private final List<Sale> generatedSales = new ArrayList<>();

    private void seedSales() {
        Random rng = new Random(2026);
        List<Product> sellable = new ArrayList<>(productsByName.values());
        sellable.sort((a, b) -> a.getName().compareTo(b.getName()));

        for (int daysAgo = 29; daysAgo >= 0; daysAgo--) {
            int salesToday = 1 + rng.nextInt(3);
            for (int s = 0; s < salesToday; s++) {
                Customer customer = pickCustomer(rng);
                LocalDateTime when = daysAgo == 0
                        ? LocalDateTime.now().minusMinutes(20 + rng.nextInt(240))
                        : LocalDateTime.now().minusDays(daysAgo).withHour(9 + rng.nextInt(9))
                        .withMinute(rng.nextInt(60)).withSecond(0).withNano(0);
                try {
                    Sale sale = createRandomSale(rng, customer, sellable, when);
                    if (sale != null) generatedSales.add(sale);
                } catch (Exception e) {
                    log.warn("Demo seeder: skipped one sale: {}", e.getMessage());
                }
            }
        }

        scenarioPendingCostSale();
        scenarioReverseSale();
        scenarioCorrectSale();
        scenarioReturn();
        scenarioCostCorrection();
    }

    private Customer pickCustomer(Random rng) {
        int roll = rng.nextInt(100);
        if (roll < 45) return customers.get(0);          // walk-in
        if (roll < 62) return customers.get(1);
        if (roll < 78) return customers.get(2);
        if (roll < 90) return customers.get(3);
        return customers.get(4);
    }

    private BigDecimal listPrice(Product product, Customer customer, ProductUnit unit) {
        BigDecimal base = customer.getPriceTier() == CustomerType.WHOLESALE
                ? product.getPriceWholesale() : product.getPriceRetail();
        if (unit == null) return base;
        if (unit.getOverridePrice() != null) return unit.getOverridePrice();
        return base.multiply(BigDecimal.valueOf(unit.getConversionFactor()));
    }

    private SaleItem line(Product product, Customer customer, ProductUnit unit, int quantity) {
        SaleItem item = new SaleItem();
        item.setProduct(product);
        item.setProductUnit(unit);
        item.setQuantity(quantity);
        item.setUnitPrice(listPrice(product, customer, unit));
        item.setDiscount(BigDecimal.ZERO);
        return item;
    }

    private Sale createRandomSale(Random rng, Customer customer, List<Product> sellable, LocalDateTime when) {
        boolean wholesale = customer.getPriceTier() == CustomerType.WHOLESALE;
        int lineCount = 1 + rng.nextInt(wholesale ? 4 : 3);
        List<SaleItem> items = new ArrayList<>();
        List<Product> used = new ArrayList<>();

        for (int i = 0; i < lineCount; i++) {
            Product product = sellable.get(rng.nextInt(sellable.size()));
            if (used.contains(product)) continue;

            int left = stockLeft.getOrDefault(product.getId(), 0);
            // keep the low-stock items low, and never sell more than we bought
            if (left <= 2) continue;

            ProductUnit unit = null;
            int quantity;
            List<ProductUnit> units = unitsByProduct.get(product.getId());
            if (wholesale && units != null && rng.nextInt(100) < 50) {
                unit = units.get(0);
                quantity = 1 + rng.nextInt(2);
                if (quantity * unit.getConversionFactor() > left / 3) { unit = null; }
            }
            if (unit == null) {
                quantity = wholesale ? 4 + rng.nextInt(12) : 1 + rng.nextInt(3);
                quantity = Math.min(quantity, Math.max(1, left / 3));
            } else {
                // quantity already chosen above
                quantity = Math.max(1, Math.min(2, left / (3 * unit.getConversionFactor())));
            }

            int baseUnits = quantity * (unit == null ? 1 : unit.getConversionFactor());
            if (baseUnits > left) continue;

            items.add(line(product, customer, unit, quantity));
            used.add(product);
            stockLeft.put(product.getId(), left - baseUnits);
        }
        if (items.isEmpty()) return null;

        Sale sale = new Sale();
        sale.setCustomer(customer);
        sale.setDate(when);
        boolean pending = wholesale && rng.nextInt(100) < 45;
        sale.setPaymentStatus(pending ? PaymentStatus.PENDING : PaymentStatus.SETTLED);
        sale.setPaymentTerm(pending ? (rng.nextBoolean() ? PaymentTerm.WEEKLY : PaymentTerm.MONTHLY) : PaymentTerm.COD);

        SaleRequestDTO request = new SaleRequestDTO();
        request.setSale(sale);
        request.setItems(items);
        request.setOverallDiscount(BigDecimal.ZERO);
        return backdate(saleService.createWithItems(request), when);
    }

    // The service stamps new sales with today's number; give the sale its real day and number.
    private Sale backdate(Sale sale, LocalDateTime when) {
        sale.setDate(when);
        sale.setSaleCode(documentNumberService.nextSaleCode(when));
        return saleRepository.save(sale);
    }

    // Sold below zero stock: the cost stays "pending" until the purchase is entered
    private void scenarioPendingCostSale() {
        try {
            Customer customer = customers.get(1);
            Sale sale = new Sale();
            sale.setCustomer(customer);
            sale.setDate(LocalDateTime.now().minusDays(2));
            sale.setPaymentStatus(PaymentStatus.SETTLED);
            sale.setPaymentTerm(PaymentTerm.COD);

            SaleRequestDTO request = new SaleRequestDTO();
            request.setSale(sale);
            request.setItems(new ArrayList<>(List.of(line(rapidTestKit, customer, null, 6))));
            request.setOverallDiscount(BigDecimal.ZERO);
            request.setAllowNegativeStock(true);
            request.setNegativeStockReason("Purchase not entered yet");
            backdate(saleService.createWithItems(request), LocalDateTime.now().minusDays(2));
        } catch (Exception e) {
            log.warn("Demo seeder: pending-cost sale skipped: {}", e.getMessage());
        }
    }

    private Sale settledSaleWithAtLeast(int lines, int fromIndex) {
        for (int i = fromIndex; i < generatedSales.size(); i++) {
            Sale s = generatedSales.get(i);
            if (s.getPaymentStatus() == PaymentStatus.SETTLED
                    && saleItemRepository.findBySaleId(s.getId()).size() >= lines) {
                return s;
            }
        }
        return null;
    }

    private void scenarioReverseSale() {
        try {
            Sale sale = settledSaleWithAtLeast(1, generatedSales.size() / 2);
            if (sale != null) {
                saleService.reverseSale(sale.getId(), "Rung up for the wrong customer");
                generatedSales.remove(sale);
            }
        } catch (Exception e) {
            log.warn("Demo seeder: sale reversal skipped: {}", e.getMessage());
        }
    }

    private void scenarioCorrectSale() {
        try {
            Sale sale = settledSaleWithAtLeast(2, generatedSales.size() - 8);
            if (sale == null) return;
            List<SaleItem> original = saleItemRepository.findBySaleId(sale.getId());
            List<SaleItem> corrected = new ArrayList<>();
            for (int i = 0; i < original.size(); i++) {
                SaleItem o = original.get(i);
                SaleItem copy = new SaleItem();
                copy.setProduct(o.getProduct());
                copy.setProductUnit(o.getProductUnit());
                copy.setQuantity(i == 0 ? Math.max(1, o.getQuantity() - 1) : o.getQuantity());
                copy.setUnitPrice(o.getUnitPrice());
                copy.setDiscount(BigDecimal.ZERO);
                corrected.add(copy);
            }
            Sale updated = new Sale();
            updated.setPaymentStatus(sale.getPaymentStatus());
            updated.setPaymentTerm(sale.getPaymentTerm());

            EditSaleRequestDTO request = new EditSaleRequestDTO();
            request.setSaleId(sale.getId());
            request.setReason("Quantity was typed in wrong");
            request.setUpdatedSale(updated);
            request.setItems(corrected);
            request.setOverallDiscount(BigDecimal.ZERO);
            saleService.editSale(request);
            generatedSales.remove(sale);
        } catch (Exception e) {
            log.warn("Demo seeder: sale correction skipped: {}", e.getMessage());
        }
    }

    private void scenarioReturn() {
        try {
            Sale sale = settledSaleWithAtLeast(1, 0);
            if (sale == null) return;
            SaleItem first = saleItemRepository.findBySaleId(sale.getId()).get(0);
            ReturnRequestDTO request = new ReturnRequestDTO();
            request.setSaleId(sale.getId());
            request.setSaleItemId(first.getId());
            request.setReturnQuantity(1);
            request.setReason("Customer changed their mind");
            saleService.processReturn(request);
        } catch (Exception e) {
            log.warn("Demo seeder: return skipped: {}", e.getMessage());
        }
    }

    // The supplier invoice showed a different price than the one typed; sold units are restated
    private void scenarioCostCorrection() {
        try {
            if (betadinePurchase != null && betadineItemId != null) {
                purchaseService.correctCost(betadinePurchase.getId(), betadineItemId, money(29500),
                        "Supplier invoice price differed from the price typed");
            }
        } catch (Exception e) {
            log.warn("Demo seeder: cost correction skipped: {}", e.getMessage());
        }
    }
}
