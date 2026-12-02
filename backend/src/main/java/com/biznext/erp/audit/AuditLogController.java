package com.biznext.erp.audit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@Validated
@RequestMapping("/api/audit")
public class AuditLogController {
    private final AuditLogService service;

    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    @GetMapping("/logs")
    public List<AuditLogResponse> getByBusiness(@RequestParam @Positive Long businessId) {
        return service.getByBusiness(businessId);
    }

    @GetMapping("/logs/user")
    public List<AuditLogResponse> getByUser(@RequestParam @NotBlank String userName) {
        return service.getByUser(userName.trim());
    }

    @GetMapping("/logs/module")
    public List<AuditLogResponse> getByModule(@RequestParam @NotBlank String moduleName) {
        return service.getByModule(moduleName.trim());
    }

    @GetMapping("/logs/date")
    public List<AuditLogResponse> getByDate(@RequestParam @Positive Long businessId,
                                           @RequestParam @NotBlank String from,
                                           @RequestParam @NotBlank String to) {
        return service.getByDate(businessId, LocalDateTime.parse(from), LocalDateTime.parse(to));
    }

    @PostMapping("/logs")
    public ResponseEntity<AuditLogResponse> create(@Valid @RequestBody AuditLogRequest request) {
        return ResponseEntity.ok(service.recordAudit(request));
    }
}
