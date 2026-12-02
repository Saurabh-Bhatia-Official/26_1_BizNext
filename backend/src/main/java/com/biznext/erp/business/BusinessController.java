package com.biznext.erp.business;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Validated
@RequestMapping("/api/businesses")
public class BusinessController {
    private final BusinessService service;

    public BusinessController(BusinessService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) @Positive Long userId) {
        return service.list(userId);
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable @Positive Long id) {
        return service.get(id);
    }

    @PostMapping
    public Map<String, Object> create(@Valid @RequestBody BusinessRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable @Positive Long id,
                                      @Valid @RequestBody BusinessRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable @Positive Long id) {
        return service.delete(id);
    }
}
