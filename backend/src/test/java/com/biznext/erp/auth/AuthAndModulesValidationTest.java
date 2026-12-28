package com.biznext.erp.auth;

import com.biznext.erp.ApiException;
import com.biznext.erp.accounts.AccountEntity;
import com.biznext.erp.accounts.AccountRepository;
import com.biznext.erp.accounts.JournalEntryRepository;
import com.biznext.erp.accounts.JournalEntryRequest;
import com.biznext.erp.accounts.JournalEntryService;
import com.biznext.erp.accounts.JournalLineRequest;
import com.biznext.erp.accounts.LedgerEntryRepository;
import com.biznext.erp.business.BusinessRequest;
import com.biznext.erp.business.BusinessService;
import com.biznext.erp.business.BusinessValidator;
import com.biznext.erp.discounts.CustomerDiscountRequest;
import com.biznext.erp.discounts.DiscountService;
import com.biznext.erp.inventory.InventoryMovementService;
import com.biznext.erp.loyalty.LoyaltyAdjustRequest;
import com.biznext.erp.loyalty.LoyaltyService;
import com.biznext.erp.returns.PurchaseReturnEntity;
import com.biznext.erp.returns.PurchaseReturnRepository;
import com.biznext.erp.returns.PurchaseReturnService;
import com.biznext.erp.returns.ReturnStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthAndModulesValidationTest {

    @Mock
    private JdbcTemplate jdbc;

    @Mock
    private JournalEntryRepository journalEntryRepository;
    @Mock
    private LedgerEntryRepository ledgerEntryRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private PurchaseReturnRepository purchaseReturnRepository;
    @Mock
    private InventoryMovementService inventoryMovementService;

    @Test
    void authLogin_shouldReturn401OnBadCredentialsAnd403OnCrossBusinessAccess() {
        AuthService authService = new AuthService(jdbc);
        String hash = new BCryptPasswordEncoder().encode("secret123");

        when(jdbc.queryForList(contains("FROM app_users"), eq("alice")))
                .thenReturn(List.of());
        ApiException missingUser = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("alice", "secret123", null)));
        assertEquals(HttpStatus.UNAUTHORIZED, missingUser.getStatus());

        when(jdbc.queryForList(contains("FROM app_users"), eq("bob")))
                .thenReturn(List.of(Map.of(
                        "id", 5L,
                        "business_id", 1L,
                        "password_hash", hash,
                        "full_name", "Bob",
                        "role", "owner",
                        "is_active", true
                )));
        when(jdbc.queryForList("SELECT id, is_active FROM businesses WHERE id = ?", 2L))
                .thenReturn(List.of(Map.of("id", 2L, "is_active", true)));
        when(jdbc.queryForObject(contains("FROM user_businesses"), eq(Integer.class), eq(5L), eq(2L)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("FROM businesses WHERE id = ? AND owner_id = ?"), eq(Integer.class), eq(2L), eq(5L)))
                .thenReturn(0);

        ApiException crossBiz = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("bob", "secret123", 2L)));
        assertEquals(HttpStatus.FORBIDDEN, crossBiz.getStatus());
    }

    @Test
    void authRegister_shouldRejectInvalidRoleAndDuplicateUsername() {
        AuthService authService = new AuthService(jdbc);

        ApiException badRole = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("newuser", "secret123", "New User", null, null, "superhacker", null)));
        assertEquals(HttpStatus.BAD_REQUEST, badRole.getStatus());

        when(jdbc.queryForObject("SELECT COUNT(*) FROM app_users WHERE LOWER(username) = ?", Integer.class, "existing"))
                .thenReturn(1);
        ApiException dup = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("existing", "secret123", "Existing", null, null, "owner", null)));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());
    }

    @Test
    void journalEntry_shouldRejectCrossBusinessAccountAndBothDebitAndCreditOnSameLine() {
        JournalEntryService journalService = new JournalEntryService(journalEntryRepository, ledgerEntryRepository, accountRepository);

        JournalEntryRequest bothPositive = new JournalEntryRequest(
                1L, "Bad line", "MANUAL", 1L, "admin",
                List.of(new JournalLineRequest(10L, 50.0, 50.0, "Both"))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> journalService.createJournalEntry(bothPositive)).getStatus());

        AccountEntity foreignAccount = new AccountEntity(2L, "1001", "Foreign Cash", "Cash");
        foreignAccount.setId(10L);
        when(accountRepository.findById(10L)).thenReturn(Optional.of(foreignAccount));

        JournalEntryRequest crossBiz = new JournalEntryRequest(
                1L, "Cross biz", "MANUAL", 1L, "admin",
                List.of(
                        new JournalLineRequest(10L, 100.0, 0.0, "Debit"),
                        new JournalLineRequest(11L, 0.0, 100.0, "Credit")
                )
        );
        ApiException ex = assertThrows(ApiException.class, () -> journalService.createJournalEntry(crossBiz));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void discountAndLoyalty_shouldEnforceBusinessRulesAndOwnership() {
        DiscountService discountService = new DiscountService(jdbc);
        LoyaltyService loyaltyService = new LoyaltyService(jdbc);

        when(jdbc.queryForList("SELECT id, business_id FROM customers WHERE id = ?", 7L))
                .thenReturn(List.of(Map.of("id", 7L, "business_id", 2L)));
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> discountService.upsertCustomer(
                        new CustomerDiscountRequest(1L, 7L, 10.0, 0.0, true))).getStatus());

        when(jdbc.queryForList("SELECT id, business_id FROM customers WHERE id = ?", 8L))
                .thenReturn(List.of(Map.of("id", 8L, "business_id", 1L)));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> discountService.upsertCustomer(
                        new CustomerDiscountRequest(1L, 8L, 10.0, 50.0, true))).getStatus());

        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> loyaltyService.adjust(
                        new LoyaltyAdjustRequest(1L, 8L, 0.0, "Zero", "admin"))).getStatus());

        when(jdbc.queryForList("SELECT id, business_id, loyalty_points FROM customers WHERE id = ?", 8L))
                .thenReturn(List.of(Map.of("id", 8L, "business_id", 1L, "loyalty_points", 20.0)));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> loyaltyService.adjust(
                        new LoyaltyAdjustRequest(1L, 8L, -50.0, "Over-deduct", "admin"))).getStatus());
    }

    @Test
    void purchaseReturn_shouldPreventDoubleApprovalAndCrossBusinessApproval() {
        PurchaseReturnService service = new PurchaseReturnService(purchaseReturnRepository, inventoryMovementService, jdbc);
        PurchaseReturnEntity entity = new PurchaseReturnEntity();
        entity.setId(5L);
        entity.setBusinessId(1L);
        entity.setStatus(ReturnStatus.APPROVED);

        when(purchaseReturnRepository.findById(5L)).thenReturn(Optional.of(entity));

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.approveReturn(5L, 2L)).getStatus());

        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> service.approveReturn(5L, 1L)).getStatus());
    }

    @Test
    void updateUser_shouldValidateEmailFormatWithoutDuplicateEmailCheck() {
        AuthService authService = new AuthService(jdbc);
        Map<String, Object> existingUser = Map.of(
                "id", 1L,
                "business_id", 1L,
                "username", "amrut",
                "full_name", "Amrut",
                "email", "amrut@gmail.com",
                "role", "owner",
                "is_active", true
        );
        when(jdbc.queryForList(contains("FROM app_users WHERE id = ?"), eq(1L)))
                .thenReturn(List.of(existingUser));

        ApiException invalidFormat = assertThrows(ApiException.class, () -> authService.updateUser(
                1L, new UpdateUserRequest("Amrut", "amrutgmail.com", null, "owner", true)));
        assertEquals(HttpStatus.BAD_REQUEST, invalidFormat.getStatus());
        assertEquals("Please enter a valid email address.", invalidFormat.getMessage());

        ApiException emptyEmail = assertThrows(ApiException.class, () -> authService.updateUser(
                1L, new UpdateUserRequest("Amrut", "   ", null, "owner", true)));
        assertEquals(HttpStatus.BAD_REQUEST, emptyEmail.getStatus());
        assertEquals("Please enter a valid email address.", emptyEmail.getMessage());

        // Same valid email allowed across update without duplicate email check
        Map<String, Object> updated = authService.updateUser(
                1L, new UpdateUserRequest("Amrut", "shared@gmail.com", null, "owner", true));
        assertEquals(1L, updated.get("id"));
    }

    @Test
    void businessValidatorAndService_shouldValidatePhoneEmailAndGstinOnCreateAndUpdate() {
        // Phone cases
        assertNotNull(BusinessValidator.validatePhone(""));
        assertNotNull(BusinessValidator.validatePhone("   "));
        assertNotNull(BusinessValidator.validatePhone("98765abc10"));
        assertNotNull(BusinessValidator.validatePhone("98765 43210"));
        assertNotNull(BusinessValidator.validatePhone("+919876543210"));
        assertNotNull(BusinessValidator.validatePhone("987654321"));
        assertNotNull(BusinessValidator.validatePhone("98765432101"));
        assertNotNull(BusinessValidator.validatePhone("5876543210"));
        assertNull(BusinessValidator.validatePhone("9876543210"));
        assertNull(BusinessValidator.validatePhone("6000000000"));

        // Email cases
        assertNotNull(BusinessValidator.validateEmail(""));
        assertNotNull(BusinessValidator.validateEmail("abc@"));
        assertNotNull(BusinessValidator.validateEmail("abc.com"));
        assertNotNull(BusinessValidator.validateEmail("abc@gmail"));
        assertNull(BusinessValidator.validateEmail("billing@company.com"));

        // GSTIN cases
        assertNotNull(BusinessValidator.validateGstin(""));
        assertNotNull(BusinessValidator.validateGstin("27AAPFU0939F1Z")); // 14 chars
        assertNotNull(BusinessValidator.validateGstin("27AAPFU0939F1ZV1")); // 16 chars
        assertNotNull(BusinessValidator.validateGstin("00AAPFU0939F1ZV")); // invalid state code
        assertNotNull(BusinessValidator.validateGstin("27123450939F1ZV")); // invalid PAN
        assertNotNull(BusinessValidator.validateGstin("27AAPFU0939F0ZV")); // invalid entity number 0
        assertNotNull(BusinessValidator.validateGstin("27AAPFU0939F1A5")); // invalid default char (not Z)
        assertNotNull(BusinessValidator.validateGstin("27AAPFU0939F1Z0")); // invalid checksum
        assertNull(BusinessValidator.validateGstin("27AAPFU0939F1ZV")); // valid GSTIN

        // Service-layer enforcement on create & update
        BusinessService service = new BusinessService(jdbc);
        BusinessRequest invalidPhoneReq = new BusinessRequest(
                "Biz", "Retail Shop", "Addr", "12345", "billing@biz.com", "27AAPFU0939F1ZV", "INR", "₹", null);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.create(invalidPhoneReq)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.update(1L, invalidPhoneReq)).getStatus());

        BusinessRequest invalidGstReq = new BusinessRequest(
                "Biz", "Retail Shop", "Addr", "9876543210", "billing@biz.com", "27AAPFU0939F1Z0", "INR", "₹", null);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.create(invalidGstReq)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.update(1L, invalidGstReq)).getStatus());

        // Valid create saves and returns created record
        when(jdbc.queryForObject(
                contains("INSERT INTO businesses"),
                eq(Number.class),
                eq("Biz"), eq("Retail Shop"), eq("Addr"),
                eq("9876543210"), eq("billing@biz.com"), eq("27AAPFU0939F1ZV"),
                eq("INR"), eq("₹"), isNull()))
                .thenReturn(10L);
        when(jdbc.queryForList("SELECT * FROM businesses WHERE id = ?", 10L))
                .thenReturn(List.of(Map.of(
                        "id", 10L,
                        "name", "Biz",
                        "phone", "9876543210",
                        "email", "billing@biz.com",
                        "gst_number", "27AAPFU0939F1ZV"
                )));

        Map<String, Object> created = service.create(new BusinessRequest(
                "Biz", "Retail Shop", "Addr", "9876543210", "billing@biz.com", "27aapfu0939f1zv", "INR", "₹", null));
        assertEquals("27AAPFU0939F1ZV", created.get("gst_number"));
    }
}
