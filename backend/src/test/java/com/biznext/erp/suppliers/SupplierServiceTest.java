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

    @Test
    void createAndUpdateSupplier_shouldRejectDuplicatePhoneAndAllowRetainingOwnPhone() {
        SupplierEntity existingOne = new SupplierEntity();
        existingOne.setId(5L);
        existingOne.setBusinessId(1L);
        existingOne.setName("ABC Wholesalers");
        existingOne.setPhone("9876543210");

        SupplierEntity existingTwo = new SupplierEntity();
        existingTwo.setId(6L);
        existingTwo.setBusinessId(1L);
        existingTwo.setName("XYZ Traders");
        existingTwo.setPhone("9123456789");

        when(repository.existsByBusinessIdAndNameIgnoreCase(1L, "Fresh Supplier")).thenReturn(false);
        when(repository.findByBusinessIdOrderByNameAsc(1L)).thenReturn(java.util.List.of(existingOne, existingTwo));
        when(repository.findById(5L)).thenReturn(Optional.of(existingOne));
        when(repository.save(any(SupplierEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Duplicate phone on create rejected
        SupplierRequest dupCreate = new SupplierRequest(
                1L, "Fresh Supplier", "9876543210", "", "", "", 0.0, true);
        ApiException dupEx = assertThrows(ApiException.class, () -> service.create(dupCreate));
        assertEquals(HttpStatus.CONFLICT, dupEx.getStatus());
        assertEquals("Mobile number already exists.", dupEx.getMessage());

        // Retaining own phone on edit succeeds
        SupplierRequest selfKeepPhone = new SupplierRequest(
                1L, "ABC Wholesalers", "9876543210", "abc@test.com", "Pune", "", 100.0, true);
        SupplierEntity updatedSelf = service.update(1L, 5L, selfKeepPhone);
        assertEquals("9876543210", updatedSelf.getPhone());

        // Editing to another supplier's phone rejected
        SupplierRequest takeOtherPhone = new SupplierRequest(
                1L, "ABC Wholesalers", "9123456789", "", "", "", 0.0, true);
        ApiException editDupEx = assertThrows(ApiException.class, () -> service.update(1L, 5L, takeOtherPhone));
        assertEquals(HttpStatus.CONFLICT, editDupEx.getStatus());
        assertEquals("Mobile number already exists.", editDupEx.getMessage());
    }
}
