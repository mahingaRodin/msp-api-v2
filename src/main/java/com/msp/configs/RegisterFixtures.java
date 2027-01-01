package com.msp.configs;

import com.msp.enums.EBusinessStatus;
import com.msp.enums.EStoreStatus;
import com.msp.enums.ESubscriptionTier;
import com.msp.enums.EUserRole;
import com.msp.enums.EUserStatus;
import com.msp.models.Branch;
import com.msp.models.Business;
import com.msp.models.Category;
import com.msp.models.Inventory;
import com.msp.models.Product;
import com.msp.models.Store;
import com.msp.models.StoreContact;
import com.msp.models.User;
import com.msp.repositories.BranchRepository;
import com.msp.repositories.BusinessRepository;
import com.msp.repositories.CategoryRepository;
import com.msp.repositories.InventoryRepository;
import com.msp.repositories.ProductRepository;
import com.msp.repositories.StoreRepository;
import com.msp.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@org.springframework.stereotype.Component
@org.springframework.context.annotation.Profile("demo")
@RequiredArgsConstructor
public class RegisterFixtures implements CommandLineRunner {
    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final StoreRepository storeRepository;
    private final BranchRepository branchRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {

        if (!"msp_demo".equals(db.queryForObject("select current_database()", String.class)))
            throw new IllegalStateException("Dedicated demo database required");
        String id = java.util.Objects.requireNonNull(System.getenv("DEMO_ID"));
        for (int i=1; i<=2; i++) {
            String domain = i+"-"+id+"@example.invalid";
            if (userRepository.findByEmail("cashier"+domain)==null) shop(i,domain);
        }
    }

    private void shop(int i,String domain) {
        String encoded = passwordEncoder.encode(UUID.randomUUID().toString());
        UUID tenantId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();

        User owner = saveUser("Aline", "Uwase", "owner"+domain, "+25078"+i+"000001",
                EUserRole.ROLE_STORE_ADMIN, tenantId, encoded, now);

        Business business = Business.builder()
                .tenantId(tenantId)
                .businessName("Demo Shop "+i)
                .legalName("Demo Shop "+i+" Ltd")
                .country("RW")
                .industry("Retail")
                .description("Demo supermarket for POSify walkthroughs")
                .subscriptionTier(ESubscriptionTier.PREMIUM)
                .status(EBusinessStatus.ACTIVE)
                .owner(owner)
                .build();
        businessRepository.save(business);

        Store store = new Store();
        store.setBrand("Demo Shop "+i);
        store.setDescription("Flagship grocery tenant used for demos");
        store.setStoreType("SUPERMARKET");
        store.setStoreAdmin(owner);
        store.setTenantId(tenantId);
        store.setContact(StoreContact.builder()
                .address("KN 4 Ave, Kigali")
                .phone("+25078"+i+"000010")
                .email("hello"+domain)
                .build());
        store = storeRepository.save(store);
        store.setStatus(EStoreStatus.ACTIVE);
        store = storeRepository.save(store);

        owner.setStore(store);
        userRepository.save(owner);

        Branch branch = Branch.builder()
                .name("Demo branch "+i)
                .address("KN 4 Ave, Nyarugenge")
                .phone("+25078"+i+"000011")
                .email("downtown"+domain)
                .workingDays(List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"))
                .openTime(LocalTime.of(8, 0))
                .closeTime(LocalTime.of(21, 0))
                .store(store)
                .tenantId(tenantId)
                .build();
        branch = branchRepository.save(branch);

        User branchMgr = saveUser("Jean", "Mugisha", "branch"+domain, "+25078"+i+"000002",
                EUserRole.ROLE_BRANCH_MANAGER, tenantId, passwordEncoder.encode(System.getenv("LOGIN_"+(i+2))), now);
        branchMgr.setStore(store);
        branchMgr.setBranch(branch);
        userRepository.save(branchMgr);
        branch.setManager(branchMgr);
        branchRepository.save(branch);

        User cashier = saveUser("Grace", "Iradukunda", "cashier"+domain, "+25078"+i+"000003",
                EUserRole.ROLE_BRANCH_CASHIER, tenantId, passwordEncoder.encode(System.getenv("LOGIN_"+i)), now);
        cashier.setStore(store);
        cashier.setBranch(branch);
        userRepository.save(cashier);


        Category category = categoryRepository.save(Category.builder().name("Demo").store(store).tenantId(tenantId).build());
        for (int price : new int[]{85000,40000,15000,5000})
            seedProduct(store,tenantId,category,"Demo pack "+price,"PACK-"+i+"-"+price,price,20,branch,"/pack.svg");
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
