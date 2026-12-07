package com.biznext.erp.suppliers;

import com.biznext.erp.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupplierServiceTest {

    private final SupplierRepository repository = mock(SupplierRepository.class);
    private final SupplierService service = new SupplierService(repository);

    @Test
    void createSupplier_shouldRegisterValidSuppliersEvenWhenGstIsShared() {
        SupplierRequest first = new SupplierRequest(
                1L,
                "ABC Wholesalers",
                "9876543210",
                "orders@abc.com",
                "Market Road, Pune",
                "27AABCU9603R1ZM",
                500.0,
                true
        );
        SupplierRequest secondBranchSameGst = new SupplierRequest(
                1L,
                "ABC Depot East",
                "9876543211",
                "east@abc.com",
                "East Ring Road, Pune",
                "27AABCU9603R1ZM",
                0.0,
                true
        );

        when(repository.existsByBusinessIdAndNameIgnoreCase(1L, "ABC Wholesalers")).thenReturn(false);
        when(repository.existsByBusinessIdAndNameIgnoreCase(1L, "ABC Depot East")).thenReturn(false);
        when(repository.save(any(SupplierEntity.class))).thenAnswer(inv -> {
            SupplierEntity e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId("ABC Wholesalers".equals(e.getName()) ? 1L : 2L);
            }
            return e;
        });

        SupplierEntity created1 = service.create(first);
        SupplierEntity created2 = service.create(secondBranchSameGst);

        assertEquals(1L, created1.getId());
        assertEquals("ABC Wholesalers", created1.getName());
        assertEquals(2L, created2.getId());
        assertEquals("27AABCU9603R1ZM", created2.getGstNumber());
        verify(repository, org.mockito.Mockito.times(2)).save(any(SupplierEntity.class));
    }

    @Test
    void createSupplier_shouldRejectMissingRequiredFieldsOrDuplicateNamePerBusiness() {
        SupplierRequest blankName = new SupplierRequest(
                1L, "   ", "9876543210", "", "", "", 0.0, true);
        ApiException missingNameEx = assertThrows(ApiException.class, () -> service.create(blankName));
        assertEquals(HttpStatus.BAD_REQUEST, missingNameEx.getStatus());

        SupplierRequest negativeBalance = new SupplierRequest(
                1L, "Valid Vendor", "9876543210", "", "", "", -10.0, true);
        ApiException negativeEx = assertThrows(ApiException.class, () -> service.create(negativeBalance));
        assertEquals(HttpStatus.BAD_REQUEST, negativeEx.getStatus());

        SupplierRequest dupName = new SupplierRequest(
                1L, "ABC Wholesalers", "9876543210", "", "", "", 0.0, true);
        when(repository.existsByBusinessIdAndNameIgnoreCase(1L, "ABC Wholesalers")).thenReturn(true);
        ApiException dupEx = assertThrows(ApiException.class, () -> service.create(dupName));
        assertEquals(HttpStatus.CONFLICT, dupEx.getStatus());
    }

    @Test
    void updateSupplier_shouldAllowSameNameForSelfAndRejectCrossBusinessMove() {
        SupplierEntity existing = new SupplierEntity();
        existing.setId(5L);
        existing.setBusinessId(1L);
        existing.setName("ABC Wholesalers");

        when(repository.findById(5L)).thenReturn(Optional.of(existing));
        when(repository.save(any(SupplierEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        SupplierRequest selfUpdate = new SupplierRequest(
                1L, "ABC Wholesalers", "9876543299", "updated@abc.com", "New Addr", "27AABCU9603R1ZM", 250.0, true);
        SupplierEntity updated = service.update(1L, 5L, selfUpdate);
        assertEquals("New Addr", updated.getAddress());

        SupplierRequest crossBizMove = new SupplierRequest(
                2L, "ABC Wholesalers", "9876543299", "", "", "", 0.0, true);
        ApiException forbidden = assertThrows(ApiException.class, () -> service.update(1L, 5L, crossBizMove));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());
    }
}
