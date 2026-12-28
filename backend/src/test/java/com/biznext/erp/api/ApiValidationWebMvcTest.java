package com.biznext.erp.api;

import com.biznext.customer.CustomerController;
import com.biznext.customer.CustomerPageResponse;
import com.biznext.customer.CustomerResponse;
import com.biznext.customer.CustomerService;
import com.biznext.erp.ApiException;
import com.biznext.erp.GlobalExceptionHandler;
import com.biznext.erp.accounts.AccountController;
import com.biznext.erp.accounts.AccountResponse;
import com.biznext.erp.accounts.AccountService;
import com.biznext.erp.accounts.JournalEntryController;
import com.biznext.erp.accounts.JournalEntryResponse;
import com.biznext.erp.accounts.JournalEntryService;
import com.biznext.erp.audit.AuditLogController;
import com.biznext.erp.audit.AuditLogService;
import com.biznext.erp.auth.AuthController;
import com.biznext.erp.auth.AuthService;
import com.biznext.erp.auth.UserController;
import com.biznext.erp.business.BusinessController;
import com.biznext.erp.business.BusinessService;
import com.biznext.erp.discounts.DiscountController;
import com.biznext.erp.discounts.DiscountService;
import com.biznext.erp.loyalty.LoyaltyController;
import com.biznext.erp.loyalty.LoyaltyService;
import com.biznext.erp.products.ProductController;
import com.biznext.erp.products.ProductService;
import com.biznext.erp.returns.PurchaseReturnController;
import com.biznext.erp.returns.PurchaseReturnService;
import com.biznext.erp.returns.SalesReturnController;
import com.biznext.erp.returns.SalesReturnService;
import com.biznext.erp.settings.SettingsController;
import com.biznext.erp.settings.SettingsService;
import com.biznext.erp.suppliers.SupplierController;
import com.biznext.erp.suppliers.SupplierService;
import com.biznext.erp.transactions.PurchaseController;
import com.biznext.erp.transactions.PurchaseService;
import com.biznext.erp.transactions.SalesController;
import com.biznext.erp.transactions.SalesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        UserController.class,
        BusinessController.class,
        SalesController.class,
        PurchaseController.class,
        CustomerController.class,
        AccountController.class,
        JournalEntryController.class,
        DiscountController.class,
        LoyaltyController.class,
        SettingsController.class,
        AuditLogController.class,
        ProductController.class,
        SalesReturnController.class,
        PurchaseReturnController.class,
        SupplierController.class
})
@Import(GlobalExceptionHandler.class)
class ApiValidationWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;
    @MockBean
    private BusinessService businessService;
    @MockBean
    private SalesService salesService;
    @MockBean
    private PurchaseService purchaseService;
    @MockBean
    private CustomerService customerService;
    @MockBean
    private AccountService accountService;
    @MockBean
    private JournalEntryService journalEntryService;
    @MockBean
    private DiscountService discountService;
    @MockBean
    private LoyaltyService loyaltyService;
    @MockBean
    private SettingsService settingsService;
    @MockBean
    private AuditLogService auditLogService;
    @MockBean
    private ProductService productService;
    @MockBean
    private SalesReturnService salesReturnService;
    @MockBean
    private PurchaseReturnService purchaseReturnService;
    @MockBean
    private SupplierService supplierService;

    // 1. Valid request inputs
    @Test
    void validRegisterAndLoginAndSaleShouldReturn200() throws Exception {
        when(authService.register(any())).thenReturn(Map.of("id", 1L, "username", "owner1", "fullName", "Owner One", "role", "owner"));
        when(authService.login(any())).thenReturn(Map.of("token", "tok", "userId", 1L, "businessId", 1L, "username", "owner1", "fullName", "Owner One", "role", "owner"));
        when(salesService.create(any())).thenReturn(Map.of("id", 10L, "invoice_no", "INV-000001", "grand_total", 100.0));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "owner1",
                                  "password": "password123",
                                  "fullName": "Owner One",
                                  "email": "owner@biznext.com",
                                  "phone": "+91 9876543210",
                                  "role": "owner",
                                  "businessId": 1
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("owner1"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "owner1",
                                  "password": "password123",
                                  "businessId": 1
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("tok"));

        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "invoiceNo": "INV-000001",
                                  "subtotal": 100.0,
                                  "discount": 0.0,
                                  "gstAmount": 0.0,
                                  "grandTotal": 100.0,
                                  "paidAmount": 100.0,
                                  "balanceDue": 0.0,
                                  "paymentMode": "Cash",
                                  "status": "completed",
                                  "items": [
                                    {
                                      "productId": 5,
                                      "quantity": 2.0,
                                      "price": 50.0,
                                      "total": 100.0
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    void validCustomerGetAndCreateShouldSucceedWithStandardizedContract() throws Exception {
        when(customerService.getAllCustomers(eq(1L), any())).thenReturn(new PageImpl<>(List.of(
                new CustomerResponse(1L, 1L, "Alice", "9876543210", "alice@example.com", "Addr", null, null, 0.0, 0.0, "2026-12-02T12:00:00")
        )));

        mockMvc.perform(get("/api/customers?businessId=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Alice"));
    }

    @Test
    void auditDateParsingAndSettingsValidationShouldReturn400() throws Exception {
        mockMvc.perform(get("/api/audit/logs/date?businessId=1&from=not-a-date&to=2026-12-02T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(settingsService.update(eq(1L), any()))
                .thenThrow(new ApiException("At least one setting entry is required.", HttpStatus.BAD_REQUEST));

        mockMvc.perform(put("/api/settings?businessId=1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("At least one setting entry is required."));
    }

    // 2. Missing required fields
    @Test
    void missingRequiredFieldsShouldReturn400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.businessId").exists())
                .andExpect(jsonPath("$.fieldErrors.invoiceNo").exists())
                .andExpect(jsonPath("$.fieldErrors.subtotal").exists())
                .andExpect(jsonPath("$.fieldErrors.grandTotal").exists())
                .andExpect(jsonPath("$.fieldErrors.items").exists());

        mockMvc.perform(post("/api/purchases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.businessId").exists())
                .andExpect(jsonPath("$.fieldErrors.supplierId").exists())
                .andExpect(jsonPath("$.fieldErrors.invoiceNo").exists())
                .andExpect(jsonPath("$.fieldErrors.items").exists());

        mockMvc.perform(get("/api/sales"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.businessId").exists());
    }

    // 3. Empty and blank values
    @Test
    void emptyAndBlankValuesShouldReturn400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "   ",
                                  "password": "   ",
                                  "fullName": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists());

        mockMvc.perform(post("/api/businesses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());

        mockMvc.perform(get("/api/auth/usernames?username=   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // 4. Invalid email and malformed JSON / invalid data types
    @Test
    void invalidEmailMalformedJsonAndTypeMismatchShouldReturn400WithoutStackTrace() throws Exception {
        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "name": "Alice",
                                  "phone": "9876543210",
                                  "email": "not-an-email"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists());

        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ malformed json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request body or invalid data type."));

        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": "not-a-number",
                                  "invoiceNo": "INV-1",
                                  "subtotal": 100.0,
                                  "grandTotal": 100.0,
                                  "items": [{"productId": 1, "quantity": 1, "price": 100, "total": 100}]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.businessId").exists());

        mockMvc.perform(get("/api/sales?businessId=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.businessId").exists());
    }

    // 5. Negative quantities and prices
    @Test
    void negativeQuantitiesAndPricesShouldReturn400() throws Exception {
        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "invoiceNo": "INV-000002",
                                  "subtotal": -10.0,
                                  "grandTotal": -10.0,
                                  "items": [
                                    {
                                      "productId": 5,
                                      "quantity": -2.0,
                                      "price": -5.0,
                                      "total": -10.0
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.subtotal").exists())
                .andExpect(jsonPath("$.fieldErrors.grandTotal").exists())
                .andExpect(jsonPath("$.fieldErrors['items[0].quantity']").exists())
                .andExpect(jsonPath("$.fieldErrors['items[0].price']").exists())
                .andExpect(jsonPath("$.fieldErrors['items[0].total']").exists());

        mockMvc.perform(post("/api/suppliers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "name": "Acme Supply",
                                  "balance": -100.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.balance").exists());
    }

    // 6. Zero and boundary values
    @Test
    void zeroIdAndZeroQuantityAndBoundaryPercentageShouldBeValidated() throws Exception {
        mockMvc.perform(get("/api/sales?businessId=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put("/api/customer-discounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "customerId": 2,
                                  "discountPercentage": 105.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.discountPercentage").exists());

        mockMvc.perform(post("/api/purchases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "supplierId": 2,
                                  "invoiceNo": "PUR-1",
                                  "subtotal": 0.0,
                                  "grandTotal": 0.0,
                                  "items": [
                                    {
                                      "productId": 5,
                                      "quantity": 0.0,
                                      "purchasePrice": 0.0,
                                      "total": 0.0
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['items[0].quantity']").exists());
    }

    // 7. Invalid payment amounts
    @Test
    void invalidPaymentAmountsShouldReturn400() throws Exception {
        mockMvc.perform(put("/api/sales/10/payment?businessId=1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 0.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        mockMvc.perform(put("/api/purchases/10/payment?businessId=1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": -25.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        when(salesService.addPayment(eq(10L), eq(1L), any()))
                .thenThrow(new ApiException("Payment amount cannot exceed remaining balance due.", HttpStatus.BAD_REQUEST));

        mockMvc.perform(put("/api/sales/10/payment?businessId=1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 9999.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Payment amount cannot exceed remaining balance due."));
    }

    // 8. Incorrect invoice totals & 9. Invalid statuses
    @Test
    void incorrectInvoiceTotalsAndInvalidStatusesShouldReturn400() throws Exception {
        when(salesService.create(any()))
                .thenThrow(new ApiException("Invoice grand total does not match calculated subtotal, discounts, and tax.", HttpStatus.BAD_REQUEST));

        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "invoiceNo": "INV-BAD-TOTAL",
                                  "subtotal": 100.0,
                                  "grandTotal": 999.0,
                                  "items": [
                                    {"productId": 1, "quantity": 1, "price": 100.0, "total": 100.0}
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invoice grand total does not match calculated subtotal, discounts, and tax."));

        when(purchaseService.create(any()))
                .thenThrow(new ApiException("Invalid purchase status. Allowed values: completed, pending, draft, received.", HttpStatus.BAD_REQUEST));

        mockMvc.perform(post("/api/purchases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "supplierId": 2,
                                  "invoiceNo": "PUR-BAD-STATUS",
                                  "subtotal": 100.0,
                                  "grandTotal": 100.0,
                                  "status": "BOGUS",
                                  "items": [
                                    {"productId": 1, "quantity": 1, "purchasePrice": 100.0, "total": 100.0}
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid purchase status. Allowed values: completed, pending, draft, received."));
    }

    // 10. Nested list validation
    @Test
    void nestedListValidationShouldValidateJournalLinesAndReturnItems() throws Exception {
        mockMvc.perform(post("/api/journal/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "description": "Bad journal lines",
                                  "lines": [
                                    {"accountId": null, "debit": -10.0, "credit": -5.0}
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].accountId']").exists())
                .andExpect(jsonPath("$.fieldErrors['lines[0].debit']").exists())
                .andExpect(jsonPath("$.fieldErrors['lines[0].credit']").exists());

        mockMvc.perform(post("/api/sales/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "salesInvoiceId": 10,
                                  "customerId": 20,
                                  "items": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.items").exists());

        mockMvc.perform(post("/api/purchases/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "purchaseInvoiceId": 10,
                                  "supplierId": 20,
                                  "items": [
                                    {"productId": 5, "quantity": -1.0, "unitPrice": 0.0}
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['items[0].quantity']").exists())
                .andExpect(jsonPath("$.fieldErrors['items[0].unitPrice']").exists());
    }

    // 11. Cross-business access, auth errors, and unexpected error safety
    @Test
    void crossBusinessOwnershipAuthAndUnexpectedErrorsShouldReturnProperStatuses() throws Exception {
        when(salesService.get(99L, 2L))
                .thenThrow(new ApiException("Access denied: sale does not belong to this business.", HttpStatus.FORBIDDEN));

        mockMvc.perform(get("/api/sales/99?businessId=2"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Access denied: sale does not belong to this business."));

        when(authService.login(any()))
                .thenThrow(new ApiException("Invalid username or password.", HttpStatus.UNAUTHORIZED));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "user1",
                                  "password": "wrongpassword"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        when(accountService.createAccount(any()))
                .thenThrow(new RuntimeException("Sensitive JDBC connection error details"));

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "code": "1001",
                                  "name": "Cash",
                                  "type": "Cash"
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."));
    }

    @Test
    void profileEmailFormatAndSupplierDuplicatePhoneEndpointsShouldEnforceValidation() throws Exception {
        mockMvc.perform(put("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Amrut",
                                  "email": "amrutgmail.com"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("Please enter a valid email address."));

        mockMvc.perform(put("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Amrut",
                                  "email": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("Please enter a valid email address."));

        when(authService.updateUser(eq(1L), any())).thenReturn(Map.of(
                "id", 1L,
                "full_name", "Amrut",
                "email", "amrut@gmail.com"
        ));
        mockMvc.perform(put("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Amrut",
                                  "email": "amrut@gmail.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("amrut@gmail.com"));

        when(supplierService.create(any()))
                .thenThrow(new ApiException("Mobile number already exists.", HttpStatus.CONFLICT));
        mockMvc.perform(post("/api/suppliers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "name": "Second Supplier",
                                  "phone": "9876543210"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Mobile number already exists."));
    }

    @Test
    void businessCreateAndUpdateShouldValidatePhoneEmailAndGstin() throws Exception {
        // 1. Empty fields rejected
        mockMvc.perform(post("/api/businesses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "",
                                  "email": "",
                                  "gstNumber": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").value("Phone number is required."))
                .andExpect(jsonPath("$.fieldErrors.email").value("Official email address is required."))
                .andExpect(jsonPath("$.fieldErrors.gstNumber").value("GST number is required."));

        // 2. Invalid phone (alphabets, <10 digits, >10 digits, invalid start digit) & invalid email & invalid GSTIN
        mockMvc.perform(post("/api/businesses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "98765abc10",
                                  "email": "abc@gmail",
                                  "gstNumber": "27AAPFU0939F1Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.email").value("Please enter a valid email address."))
                .andExpect(jsonPath("$.fieldErrors.gstNumber").value("GST number must be exactly 15 characters."));

        mockMvc.perform(put("/api/businesses/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "5876543210",
                                  "email": "abc.com",
                                  "gstNumber": "27AAPFU0939F1Z0"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.email").value("Please enter a valid email address."))
                .andExpect(jsonPath("$.fieldErrors.gstNumber").value("GSTIN checksum is invalid. Please check the number."));

        mockMvc.perform(put("/api/businesses/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "98765432101",
                                  "email": "abc@",
                                  "gstNumber": "00AAPFU0939F1ZV"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.gstNumber").value("GSTIN contains an invalid Indian state code."));

        // 3. Valid payload succeeds for both create and update
        when(businessService.create(any())).thenReturn(Map.of(
                "id", 1L,
                "name", "Apex Traders",
                "phone", "9876543210",
                "email", "billing@apextraders.com",
                "gst_number", "27AAPFU0939F1ZV"
        ));
        when(businessService.update(eq(1L), any())).thenReturn(Map.of(
                "id", 1L,
                "name", "Apex Traders",
                "phone", "8876543210",
                "email", "billing@apextraders.com",
                "gst_number", "27AAPFU0939F1ZV"
        ));

        mockMvc.perform(post("/api/businesses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "9876543210",
                                  "email": "billing@apextraders.com",
                                  "gstNumber": "27AAPFU0939F1ZV"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gst_number").value("27AAPFU0939F1ZV"));

        mockMvc.perform(put("/api/businesses/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Apex Traders",
                                  "phone": "8876543210",
                                  "email": "billing@apextraders.com",
                                  "gstNumber": "27AAPFU0939F1ZV"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("8876543210"));
    }
}
