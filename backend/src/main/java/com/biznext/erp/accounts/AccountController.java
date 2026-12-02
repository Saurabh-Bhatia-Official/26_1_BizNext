package com.biznext.erp.accounts;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/accounts")
public class AccountController {
    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping
    public List<AccountResponse> getAccounts(@RequestParam @Positive Long businessId) {
        return service.getAccounts(businessId);
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody AccountRequest request) {
        return ResponseEntity.ok(service.createAccount(request));
    }

    @PutMapping("/{id}")
    public AccountResponse updateAccount(@PathVariable @Positive Long id,
                                         @RequestParam @Positive Long businessId,
                                         @Valid @RequestBody AccountRequest request) {
        return service.updateAccount(businessId, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAccount(@PathVariable @Positive Long id,
                                              @RequestParam @Positive Long businessId) {
        service.deleteAccount(businessId, id);
        return ResponseEntity.noContent().build();
    }
}
