package com.biznext.erp.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Validated
@RequestMapping("/api")
public class UserController {
    private final AuthService service;

    public UserController(AuthService service) {
        this.service = service;
    }

    @GetMapping("/auth/usernames")
    public Map<String, Object> usernameTaken(@RequestParam @NotBlank String username) {
        return service.usernameTaken(username);
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users(@RequestParam(required = false) @Positive Long businessId) {
        return service.listUsers(businessId);
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> get(@PathVariable @Positive Long id) {
        return service.getUser(id);
    }

    @PutMapping("/users/{id}")
    public Map<String, Object> update(@PathVariable @Positive Long id,
                                      @Valid @RequestBody UpdateUserRequest request) {
        return service.updateUser(id, request);
    }

    @PutMapping("/users/{id}/password")
    public Map<String, Object> changePassword(@PathVariable @Positive Long id,
                                              @Valid @RequestBody ChangePasswordRequest request) {
        return service.changePassword(id, request);
    }
}
