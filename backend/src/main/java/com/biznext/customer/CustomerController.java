package com.biznext.customer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public CustomerPageResponse getAllCustomers(@RequestParam @Positive Long businessId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return CustomerPageResponse.from(customerService.getAllCustomers(businessId, pageable(page, size)));
    }

    @GetMapping("/{id}")
    public CustomerResponse getCustomerById(@PathVariable @Positive Long id, @RequestParam @Positive Long businessId) {
        return customerService.getCustomerById(businessId, id);
    }

    @GetMapping("/search")
    public CustomerPageResponse searchCustomers(@RequestParam @Positive Long businessId, @RequestParam String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return CustomerPageResponse.from(customerService.searchCustomers(businessId, q, pageable(page, size)));
    }

    @GetMapping("/filter")
    public CustomerPageResponse filterCustomers(
            @RequestParam @Positive Long businessId,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) @Positive Long customerTypeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return CustomerPageResponse.from(customerService.filterCustomers(
            businessId, name, phone, email, customerTypeId, pageable(page, size)));
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> createCustomer(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse response = customerService.createCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public CustomerResponse updateCustomer(@PathVariable @Positive Long id, @Valid @RequestBody CustomerRequest request) {
        return customerService.updateCustomer(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCustomer(@PathVariable @Positive Long id, @RequestParam @Positive Long businessId) {
        customerService.deleteCustomer(businessId, id);
        return ResponseEntity.noContent().build();
    }

    private Pageable pageable(int page, int size) {
        if (page < 0 || size < 1 || size > 200) {
            throw new CustomerApiException("page must be non-negative and size must be between 1 and 200.");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name"));
    }
}
