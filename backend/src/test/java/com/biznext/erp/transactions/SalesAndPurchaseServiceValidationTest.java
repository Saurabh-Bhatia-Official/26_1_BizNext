package com.biznext.erp.transactions;

import com.biznext.erp.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesAndPurchaseServiceValidationTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private SalesService salesService;

    @InjectMocks
    private PurchaseService purchaseService;

    @Test
    void createSale_shouldRejectIncorrectSubtotal() {
        stubActiveBusinessAndNoDuplicate("sales", 1L, "INV-1");
        stubOwnedProduct(10L, 1L, 50.0, true);

        SaleRequest request = new SaleRequest(
                1L, "INV-1", null,
                200.0, 0.0, 0.0, 200.0, 200.0, 0.0,
                "Cash", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );

        ApiException ex = assertThrows(ApiException.class, () -> salesService.create(request));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(ex.getMessage().contains("subtotal"));
    }

    @Test
    void createSale_shouldRejectIncorrectGrandTotal() {
        stubActiveBusinessAndNoDuplicate("sales", 1L, "INV-2");
        stubOwnedProduct(10L, 1L, 50.0, true);

        SaleRequest request = new SaleRequest(
                1L, "INV-2", null,
                100.0, 10.0, 18.0, 150.0, 150.0, 0.0,
                "Cash", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 18.0, 118.0))
        );

        ApiException ex = assertThrows(ApiException.class, () -> salesService.create(request));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(ex.getMessage().contains("grand total"));
    }

    @Test
    void createSale_shouldRejectInvalidPaymentModeAndStatus() {
        stubActiveBusinessAndNoDuplicate("sales", 1L, "INV-3");

        SaleRequest badMode = new SaleRequest(
                1L, "INV-3", null,
                100.0, 0.0, 0.0, 100.0, 100.0, 0.0,
                "Bitcoin", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> salesService.create(badMode)).getStatus());

        SaleRequest badStatus = new SaleRequest(
                1L, "INV-3", null,
                100.0, 0.0, 0.0, 100.0, 100.0, 0.0,
                "Cash", null, null, "voided", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> salesService.create(badStatus)).getStatus());
    }

    @Test
    void createSale_shouldRejectCrossBusinessCustomerAndProduct() {
        stubActiveBusinessAndNoDuplicate("sales", 1L, "INV-4");
        when(jdbc.queryForList(contains("FROM customers"), eq(99L)))
                .thenReturn(List.of(Map.of("id", 99L, "business_id", 2L, "loyalty_points", 0.0)));

        SaleRequest crossCustomer = new SaleRequest(
                1L, "INV-4", 99L,
                100.0, 0.0, 0.0, 100.0, 100.0, 0.0,
                "Cash", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );

        ApiException ex = assertThrows(ApiException.class, () -> salesService.create(crossCustomer));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());

        stubOwnedProduct(10L, 2L, 50.0, true);
        SaleRequest crossProduct = new SaleRequest(
                1L, "INV-4", null,
                100.0, 0.0, 0.0, 100.0, 100.0, 0.0,
                "Cash", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );
        ApiException prodEx = assertThrows(ApiException.class, () -> salesService.create(crossProduct));
        assertEquals(HttpStatus.FORBIDDEN, prodEx.getStatus());
    }

    @Test
    void createSale_shouldRejectPaidPlusBalanceMismatchAndCreditWithoutCustomer() {
        stubActiveBusinessAndNoDuplicate("sales", 1L, "INV-5");
        stubOwnedProduct(10L, 1L, 50.0, true);

        SaleRequest creditNoCustomer = new SaleRequest(
                1L, "INV-5", null,
                100.0, 0.0, 0.0, 100.0, 0.0, 100.0,
                "Credit", null, null, "pending", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> salesService.create(creditNoCustomer)).getStatus());

        when(jdbc.queryForList(contains("FROM customers"), eq(5L)))
                .thenReturn(List.of(Map.of("id", 5L, "business_id", 1L, "loyalty_points", 0.0)));
        SaleRequest badSplit = new SaleRequest(
                1L, "INV-5", 5L,
                100.0, 0.0, 0.0, 100.0, 40.0, 10.0,
                "Cash", null, null, "completed", 0.0, 0.0, 0.0,
                List.of(new SaleItemRequest(10L, 2.0, 50.0, 30.0, 0.0, 0.0, 100.0))
        );
        ApiException ex = assertThrows(ApiException.class, () -> salesService.create(badSplit));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(ex.getMessage().contains("Paid amount plus balance due"));
    }

    @Test
    void salePayment_shouldRejectOverpaymentAndCrossBusinessAndVoided() {
        when(jdbc.queryForList("SELECT * FROM sales WHERE id = ?", 10L))
                .thenReturn(List.of(Map.of("id", 10L, "business_id", 1L, "status", "pending", "balance_due", 50.0)));

        ApiException overpay = assertThrows(ApiException.class,
                () -> salesService.addPayment(10L, 1L, new PaymentRequest(1L, 75.0, "Cash", null)));
        assertEquals(HttpStatus.BAD_REQUEST, overpay.getStatus());

        ApiException crossBiz = assertThrows(ApiException.class,
                () -> salesService.addPayment(10L, 2L, new PaymentRequest(2L, 25.0, "Cash", null)));
        assertEquals(HttpStatus.FORBIDDEN, crossBiz.getStatus());

        when(jdbc.queryForList("SELECT * FROM sales WHERE id = ?", 11L))
                .thenReturn(List.of(Map.of("id", 11L, "business_id", 1L, "status", "voided", "balance_due", 50.0)));
        ApiException voided = assertThrows(ApiException.class,
                () -> salesService.addPayment(11L, 1L, new PaymentRequest(1L, 25.0, "Cash", null)));
        assertEquals(HttpStatus.BAD_REQUEST, voided.getStatus());
    }

    @Test
    void createPurchase_shouldValidateSupplierOwnershipTotalsAndPaymentStatus() {
        stubActiveBusinessAndNoDuplicate("purchases", 1L, "PUR-1");
        when(jdbc.queryForList(contains("FROM suppliers"), eq(7L)))
                .thenReturn(List.of(Map.of("id", 7L, "business_id", 2L, "is_active", true)));

        PurchaseRequest crossSupplier = new PurchaseRequest(
                1L, 7L, "PUR-1",
                100.0, 0.0, 0.0, 100.0, 0.0, 100.0,
                "unpaid", "completed", null, null, null,
                List.of(new PurchaseItemRequest(10L, 2.0, 50.0, 0.0, 0.0, 100.0))
        );
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> purchaseService.create(crossSupplier)).getStatus());

        when(jdbc.queryForList(contains("FROM suppliers"), eq(7L)))
                .thenReturn(List.of(Map.of("id", 7L, "business_id", 1L, "is_active", true)));
        PurchaseRequest badPayStatus = new PurchaseRequest(
                1L, 7L, "PUR-1",
                100.0, 0.0, 0.0, 100.0, 0.0, 100.0,
                "unknown_status", "completed", null, null, null,
                List.of(new PurchaseItemRequest(10L, 2.0, 50.0, 0.0, 0.0, 100.0))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> purchaseService.create(badPayStatus)).getStatus());

        stubOwnedProduct(10L, 1L, 0.0, true);
        PurchaseRequest badTotal = new PurchaseRequest(
                1L, 7L, "PUR-1",
                100.0, 0.0, 10.0, 500.0, 0.0, 500.0,
                "unpaid", "completed", null, null, null,
                List.of(new PurchaseItemRequest(10L, 2.0, 50.0, 0.0, 10.0, 110.0))
        );
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> purchaseService.create(badTotal)).getStatus());
    }

    @Test
    void purchasePayment_shouldRejectOverpaymentAndCrossBusiness() {
        when(jdbc.queryForList("SELECT * FROM purchases WHERE id = ?", 20L))
                .thenReturn(List.of(Map.of("id", 20L, "business_id", 1L, "status", "completed", "balance_due", 80.0)));

        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class,
                        () -> purchaseService.addPayment(20L, 1L, new PaymentRequest(1L, 100.0, null, null))).getStatus());

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class,
                        () -> purchaseService.addPayment(20L, 2L, new PaymentRequest(2L, 50.0, null, null))).getStatus());
    }

    private void stubActiveBusinessAndNoDuplicate(String table, Long businessId, String invoiceNo) {
        when(jdbc.queryForList("SELECT id, is_active FROM businesses WHERE id = ?", businessId))
                .thenReturn(List.of(Map.of("id", businessId, "is_active", true)));
        when(jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE business_id = ? AND invoice_no = ?",
                Integer.class, businessId, invoiceNo)).thenReturn(0);
    }

    private void stubOwnedProduct(Long productId, Long businessId, double stock, boolean active) {
        when(jdbc.queryForList(contains("FROM products"), eq(productId)))
                .thenReturn(List.of(Map.of("id", productId, "business_id", businessId, "stock_quantity", stock, "is_active", active)));
    }
}
