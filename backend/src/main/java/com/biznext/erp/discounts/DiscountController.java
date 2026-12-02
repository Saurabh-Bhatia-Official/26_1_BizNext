package com.biznext.erp.discounts;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@Validated
@RequestMapping("/api")
public class DiscountController {
    private final DiscountService service;

    public DiscountController(DiscountService service) {
        this.service = service;
    }

    @GetMapping("/customer-discounts")
    public Map<String, Object> getCustomer(@RequestParam @Positive Long businessId,
                                           @RequestParam @Positive Long customerId) {
        return service.getCustomer(businessId, customerId);
    }

    @PutMapping("/customer-discounts")
    public Map<String, Object> upsertCustomer(@Valid @RequestBody CustomerDiscountRequest request) {
        return service.upsertCustomer(request);
    }

    @DeleteMapping("/customer-discounts/{id}")
    public void deleteCustomer(@PathVariable @Positive Long id,
                               @RequestParam(required = false) @Positive Long businessId) {
        service.deleteCustomer(id, businessId);
    }

    @GetMapping("/product-discounts")
    public Map<String, Object> getProduct(@RequestParam @Positive Long businessId,
                                          @RequestParam @Positive Long productId) {
        return service.getProduct(businessId, productId);
    }

    @PutMapping("/product-discounts")
    public Map<String, Object> upsertProduct(@Valid @RequestBody ProductDiscountRequest request) {
        return service.upsertProduct(request);
    }

    @DeleteMapping("/product-discounts/{id}")
    public void deleteProduct(@PathVariable @Positive Long id,
                              @RequestParam(required = false) @Positive Long businessId) {
        service.deleteProduct(id, businessId);
    }
}
