package com.biznext.customer;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerServiceTest {

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final SalesRepository salesRepository = mock(SalesRepository.class);
    private final LedgerRepository ledgerRepository = mock(LedgerRepository.class);
    private final CustomerService customerService = new CustomerService(customerRepository, salesRepository, ledgerRepository);

    @Test
    void createCustomer_shouldSucceedWithFreshMobileNumber() {
        CustomerRequest request = new CustomerRequest(
                1L,
                "demo",
                "7878787878",
                "demo@example.com",
                "pune",
                "22AAAAA0000A1Z5",
                null,
                100.0,
                0.0
        );

        when(customerRepository.findByBusinessIdAndPhoneNormalized(1L, "7878787878")).thenReturn(Optional.empty());
        when(customerRepository.save(any(CustomerEntity.class))).thenAnswer(inv -> {
            CustomerEntity e = inv.getArgument(0);
            e.setId(101L);
            return e;
        });

        CustomerResponse response = customerService.createCustomer(request);
        assertEquals(101L, response.id());
        assertEquals("demo", response.name());
        assertEquals("7878787878", response.phone());
        assertEquals(100.0, response.balance());
        verify(customerRepository).save(any(CustomerEntity.class));
    }

    @Test
    void createCustomer_shouldRejectDuplicatePhonePerBusinessAndAllowDifferentBusiness() {
        CustomerRequest request = new CustomerRequest(
                1L,
                "Alice Johnson",
                "9876543210",
                "alice@example.com",
                "Street One",
                "22AAAAA0000A1Z5",
                2L,
                0.0,
                0.0
        );

        CustomerEntity existing = new CustomerEntity();
        existing.setId(11L);
        existing.setBusinessId(1L);
        existing.setPhone("9876543210");

        when(customerRepository.findByBusinessIdAndPhoneNormalized(1L, "9876543210")).thenReturn(Optional.of(existing));
        when(customerRepository.findByBusinessIdAndPhoneNormalized(2L, "9876543210")).thenReturn(Optional.empty());
        when(customerRepository.save(any(CustomerEntity.class))).thenAnswer(inv -> {
            CustomerEntity e = inv.getArgument(0);
            e.setId(12L);
            return e;
        });

        CustomerApiException exception = assertThrows(CustomerApiException.class, () -> customerService.createCustomer(request));
        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertTrue(exception.getMessage().contains("already exists"));

        CustomerRequest otherBizRequest = new CustomerRequest(
                2L,
                "Alice Branch 2",
                "9876543210",
                "alice2@example.com",
                "Street Two",
                "22AAAAA0000A1Z5",
                null,
                0.0,
                0.0
        );
        CustomerResponse branch2 = customerService.createCustomer(otherBizRequest);
        assertEquals(12L, branch2.id());
        assertEquals(2L, branch2.businessId());
    }

    @Test
    void updateCustomer_shouldAllowOwnPhoneAndRejectAnotherCustomersPhone() {
        CustomerEntity existing = new CustomerEntity();
        existing.setId(11L);
        existing.setBusinessId(1L);
        existing.setName("Demo Customer");
        existing.setPhone("7878787878");

        CustomerEntity otherCustomer = new CustomerEntity();
        otherCustomer.setId(22L);
        otherCustomer.setBusinessId(1L);
        otherCustomer.setName("Other Customer");
        otherCustomer.setPhone("9876543210");

        when(customerRepository.findByIdAndBusinessId(11L, 1L)).thenReturn(Optional.of(existing));
        when(customerRepository.findByBusinessIdAndPhoneNormalized(1L, "7878787878")).thenReturn(Optional.of(existing));
        when(customerRepository.findByBusinessIdAndPhoneNormalized(1L, "9876543210")).thenReturn(Optional.of(otherCustomer));
        when(customerRepository.save(any(CustomerEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Update self without changing mobile number -> must succeed
        CustomerRequest selfUpdate = new CustomerRequest(
                1L, "Demo Updated", "7878787878", "demo@example.com", "pune", "22AAAAA0000A1Z5", null, 150.0, 0.0);
        CustomerResponse updated = customerService.updateCustomer(11L, selfUpdate);
        assertEquals("Demo Updated", updated.name());
        assertEquals("7876543210".length(), updated.phone().length());

        // Update using another customer's mobile -> must fail with CONFLICT
        CustomerRequest conflictUpdate = new CustomerRequest(
                1L, "Demo Updated", "9876543210", "demo@example.com", "pune", "22AAAAA0000A1Z5", null, 150.0, 0.0);
        CustomerApiException conflict = assertThrows(CustomerApiException.class,
                () -> customerService.updateCustomer(11L, conflictUpdate));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
        assertTrue(conflict.getMessage().contains("already exists"));
    }

    @Test
    void deleteCustomer_shouldRejectWhenSalesExist() {
        CustomerEntity customer = new CustomerEntity();
        customer.setId(22L);
        customer.setBusinessId(1L);
        customer.setName("Linked Customer");

        when(customerRepository.findByIdAndBusinessId(22L, 1L)).thenReturn(Optional.of(customer));
        when(salesRepository.existsByBusinessIdAndCustomerId(1L, 22L)).thenReturn(true);

        CustomerApiException exception = assertThrows(CustomerApiException.class, () -> customerService.deleteCustomer(1L, 22L));
        assertTrue(exception.getMessage().contains("cannot be deleted"));
    }
}
