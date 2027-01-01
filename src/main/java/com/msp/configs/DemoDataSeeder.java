package com.msp.configs;

import com.msp.enums.EBusinessStatus;
import com.msp.enums.EStoreStatus;
import com.msp.enums.ESubscriptionTier;
import com.msp.enums.EUserRole;
import com.msp.enums.EUserStatus;
import com.msp.models.Branch;
import com.msp.models.Business;
import com.msp.models.Category;
import com.msp.models.Customer;
import com.msp.models.Inventory;
import com.msp.models.Product;
import com.msp.models.Store;
import com.msp.models.StoreContact;
import com.msp.models.User;
import com.msp.repositories.BranchRepository;
import com.msp.repositories.BusinessRepository;
import com.msp.repositories.CategoryRepository;
import com.msp.repositories.CustomerRepository;
import com.msp.repositories.InventoryRepository;
import com.msp.repositories.ProductRepository;
import com.msp.repositories.StoreRepository;
import com.msp.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Demo catalog so every role can walk the UI without manual setup.
 * Enable with DEMO_SEED=true / app.demo.seed=true.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "app.demo.seed", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements CommandLineRunner {

    @org.springframework.beans.factory.annotation.Value("${DEMO_SEED_PASSWORD}")
    private String demoPassword;
    private static final String MANAGER_EMAIL = "manager@posify.demo";
    private static final String CUSTOMER_EMAIL = "customer@posify.demo";

    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final StoreRepository storeRepository;
    private final BranchRepository branchRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.findByEmail(MANAGER_EMAIL) != null) {
            log.info("Demo data already present — skipping seed");
            ensureDemoCustomerProfile();
            return;
        }

        log.info("=== Seeding demo tenant (Kigali Fresh Mart) ===");
        if (demoPassword.isBlank()) throw new IllegalStateException("DEMO_SEED_PASSWORD is required");
        String encoded = passwordEncoder.encode(demoPassword);
        UUID tenantId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();

        User owner = saveUser("Aline", "Uwase", MANAGER_EMAIL, "+250780000001",
                EUserRole.ROLE_STORE_ADMIN, tenantId, encoded, now);

        Business business = Business.builder()
                .tenantId(tenantId)
                .businessName("Kigali Fresh Mart")
                .legalName("Kigali Fresh Mart Ltd")
                .country("RW")
                .industry("Retail")
                .description("Demo supermarket for POSify walkthroughs")
                .subscriptionTier(ESubscriptionTier.PREMIUM)
                .status(EBusinessStatus.ACTIVE)
                .owner(owner)
                .build();
        businessRepository.save(business);

        Store store = new Store();
        store.setBrand("Kigali Fresh Mart");
        store.setDescription("Flagship grocery tenant used for demos");
        store.setStoreType("SUPERMARKET");
        store.setStoreAdmin(owner);
        store.setTenantId(tenantId);
        store.setContact(StoreContact.builder()
                .address("KN 4 Ave, Kigali")
                .phone("+250780000010")
                .email("hello@posify.demo")
                .build());
        store = storeRepository.save(store);
        store.setStatus(EStoreStatus.ACTIVE);
        store = storeRepository.save(store);

        owner.setStore(store);
        userRepository.save(owner);

        Branch branch = Branch.builder()
                .name("Downtown Kigali")
                .address("KN 4 Ave, Nyarugenge")
                .phone("+250780000011")
                .email("downtown@posify.demo")
                .workingDays(List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"))
                .openTime(LocalTime.of(8, 0))
                .closeTime(LocalTime.of(21, 0))
                .store(store)
                .tenantId(tenantId)
                .build();
        branch = branchRepository.save(branch);

        User branchMgr = saveUser("Jean", "Mugisha", "branch@posify.demo", "+250780000002",
                EUserRole.ROLE_BRANCH_MANAGER, tenantId, encoded, now);
        branchMgr.setStore(store);
        branchMgr.setBranch(branch);
        userRepository.save(branchMgr);
        branch.setManager(branchMgr);
        branchRepository.save(branch);

        User cashier = saveUser("Grace", "Iradukunda", "cashier@posify.demo", "+250780000003",
                EUserRole.ROLE_BRANCH_CASHIER, tenantId, encoded, now);
        cashier.setStore(store);
        cashier.setBranch(branch);
        userRepository.save(cashier);

        User customer = saveUser("Eric", "Niyonzima", CUSTOMER_EMAIL, "+250780000004",
                EUserRole.ROLE_CUSTOMER, tenantId, encoded, now);
        customer.setStore(store);
        userRepository.save(customer);
        saveCustomerProfile(customer);

        Category groceries = categoryRepository.save(Category.builder()
                .name("Groceries").store(store).tenantId(tenantId).build());
        Category beverages = categoryRepository.save(Category.builder()
                .name("Beverages").store(store).tenantId(tenantId).build());
        Category household = categoryRepository.save(Category.builder()
                .name("Household").store(store).tenantId(tenantId).build());

        seedProduct(store, tenantId, groceries, "Inyange Milk 1L", "MILK-1L", 1200, 80, branch,
                "https://images.unsplash.com/photo-1563636619-e9143da7973b?auto=format&fit=crop&w=800&q=80");
        seedProduct(store, tenantId, groceries, "Akabanga 125ml", "AKABANGA-125", 1500, 40, branch,
                "https://images.unsplash.com/photo-1596040033229-a9821ebd058d?auto=format&fit=crop&w=800&q=80");
        seedProduct(store, tenantId, beverages, "Coca-Cola 500ml", "COKE-500", 800, 120, branch,
                "https://images.unsplash.com/photo-1629203851122-3726ecdf080e?auto=format&fit=crop&w=800&q=80");
        seedProduct(store, tenantId, beverages, "Rwanda Mountain Tea", "TEA-500", 2500, 35, branch,
                "https://images.unsplash.com/photo-1564890369478-c89ca6d59b2f?auto=format&fit=crop&w=800&q=80");
        seedProduct(store, tenantId, household, "Savon de Marseille", "SOAP-MAR", 1800, 50, branch,
                "https://images.unsplash.com/photo-1584305574647-0cc949ae2d0e?auto=format&fit=crop&w=800&q=80");

        log.info("Demo seed complete");
    }

    private void ensureDemoCustomerProfile() {
        User customerUser = userRepository.findByEmail(CUSTOMER_EMAIL);
        if (customerUser == null) {
            return;
        }
        saveCustomerProfile(customerUser);
    }

    private void saveCustomerProfile(User customerUser) {
        if (customerRepository.findByEmail(customerUser.getEmail()).isPresent()) {
            return;
        }
        customerRepository.save(Customer.builder()
                .firstName(customerUser.getFirstName())
                .lastName(customerUser.getLastName())
                .email(customerUser.getEmail())
                .phone(customerUser.getPhone())
                .role(EUserRole.ROLE_CUSTOMER)
                .password(customerUser.getPassword())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
        log.info("Created Customer profile for {}", customerUser.getEmail());
    }

    private User saveUser(String first, String last, String email, String phone,
                          EUserRole role, UUID tenantId, String encoded, LocalDateTime now) {
        User user = User.builder()
                .firstName(first)
                .lastName(last)
                .email(email)
                .phone(phone)
                .role(role)
                .password(encoded)
                .userStatus(EUserStatus.ACTIVE)
                .emailVerified(true)
                .tenantId(tenantId)
                .createdAt(now)
                .updatedAt(now)
                .lastLogin(now)
                .build();
        return userRepository.save(user);
    }

    private void seedProduct(Store store, UUID tenantId, Category category, String name, String sku,
                             double price, int qty, Branch branch, String image) {
        Product product = productRepository.save(Product.builder()
                .name(name)
                .sku(sku)
                .description(name)
                .mrp(price)
                .sellingPrice(price)
                .brand("POSify")
                .image(image)
                .category(category)
                .store(store)
                .tenantId(tenantId)
                .build());
        inventoryRepository.save(Inventory.builder()
                .branch(branch)
                .product(product)
                .quantity(qty)
                .build());
    }
}
